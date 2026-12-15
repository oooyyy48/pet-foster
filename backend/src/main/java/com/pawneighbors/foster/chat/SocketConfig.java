package com.pawneighbors.foster.chat;

import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.security.jwt.JwtTokenService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.io.IOException;
import java.security.Principal;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

@Configuration
@EnableWebSocketMessageBroker
public class SocketConfig implements WebSocketMessageBrokerConfigurer {
    private static final Logger LOG=LoggerFactory.getLogger(SocketConfig.class);
    private final ConcurrentHashMap<String,WebSocketSession> connections=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String,String> credentials=new ConcurrentHashMap<>();
    private final AccountIdentityService identities;
    private final JwtTokenService tokens;
    private final String[] origins;

    public SocketConfig(AccountIdentityService identities,JwtTokenService tokens,
                        @Value("${foster.cors.origins}") String origins) {
        this.identities=identities;
        this.tokens=tokens;
        this.origins=Arrays.stream(origins.split(",")).map(String::strip).filter(s->!s.isEmpty()).toArray(String[]::new);
    }

    @Bean(name="taskScheduler")
    public ThreadPoolTaskScheduler chatHeartbeat() {
        var scheduler=new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("chat-heartbeat-");
        scheduler.setPoolSize(2);
        return scheduler;
    }

    @Override public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/api/v1/ws").setAllowedOrigins(origins);
    }

    @Override public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue").setHeartbeatValue(new long[]{10000,10000}).setTaskScheduler(chatHeartbeat());
        registry.setApplicationDestinationPrefixes("/app");
        // One private destination can fan out to multiple browser sessions. Clients
        // resolve invalidations against committed message IDs, independent of frame order.
    }

    @Override public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.setTimeToFirstMessage(10000).setMessageSizeLimit(16384);
        registry.addDecoratorFactory(handler->new WebSocketHandlerDecorator(handler) {
            @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                connections.put(session.getId(),session);
                LOG.debug("Chat connections: {}",connections.size());
                super.afterConnectionEstablished(session);
            }
            @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status) throws Exception {
                credentials.remove(session.getId());
                connections.remove(session.getId());
                LOG.debug("Chat connection closed with code {}, remaining {}", status.getCode(), connections.size());
                if (status.getCode() != 1000 && status.getCode() != 1001) {
                    LOG.warn("Chat disconnected with code {}", status.getCode());
                }
                super.afterConnectionClosed(session,status);
            }
        });
    }

    private CurrentActor verify(String token) {
        if (token==null || token.length()>2048) return null;
        return tokens.verifySession(token).map(t->identities.findSessionActor(t.accountId(),t.version()))
                .filter(a->!a.mustChangePassword()).orElse(null);
    }

    private void reject(String id) {
        var connection=connections.get(id);
        credentials.remove(id);
        try {
            if (connection!=null) connection.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException ignored) {
            LOG.debug("Chat connection closed during validation");
        }
    }

    @Scheduled(fixedDelay=10000)
    public void expire() {
        credentials.forEach((id,token)->{ if (verify(token)==null) reject(id); });
    }

    record Identity(CurrentActor actor) implements Principal {
        public String getName() { return Long.toString(actor.id()); }
        @Override public String toString() { return getName(); }
    }

    @Override public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message,MessageChannel channel) {
                var h=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);
                if (h==null || h.getCommand()==null || h.getCommand()==StompCommand.DISCONNECT) return message;
                String id=h.getSessionId();
                var command=h.getCommand();
                if (command==StompCommand.CONNECT || command==StompCommand.STOMP) {
                    String auth=h.getFirstNativeHeader("Authorization");
                    h.removeNativeHeader("Authorization");
                    String token=auth!=null && auth.startsWith("Bearer ")?auth.substring(7):null;
                    var actor=verify(token);
                    if (actor!=null && connections.containsKey(id) && credentials.putIfAbsent(id,token)==null) {
                        h.setUser(new Identity(actor));
                        return message;
                    }
                } else if (h.getUser() instanceof Identity user && user.actor().equals(verify(credentials.get(id)))) {
                    if (command==StompCommand.SUBSCRIBE && "/user/queue/messages".equals(h.getDestination())
                            || command==StompCommand.SEND && "/app/messages".equals(h.getDestination())
                            || command==StompCommand.UNSUBSCRIBE) return message;
                }
                reject(id);
                return null;
            }
        });
    }

    @Override public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message,MessageChannel channel) {
                var headers=message.getHeaders();
                String id=SimpMessageHeaderAccessor.getSessionId(headers);
                if (id!=null && SimpMessageHeaderAccessor.getDestination(headers)!=null && verify(credentials.get(id))==null) {
                    reject(id);
                    return null;
                }
                return message;
            }
        });
    }
}
