package com.pawneighbors.foster.assistant.graph;

import com.pawneighbors.foster.assistant.model.AssistantTypes.Intent;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class AssistantRouting {
    private static final Pattern URGENT = Pattern.compile("呼吸困难|昏迷|抽搐|误食|中毒|大量出血|兽医|急救");
    private static final Pattern BUSINESS = Pattern.compile("取消|退款|退费|投诉|申诉|付款|支付|充值");
    private static final Pattern ORDER = Pattern.compile("订单|预约|预订|接单|寄养单");
    private static final Pattern STATUS = Pattern.compile("状态|进度|到哪|怎么样|如何了|是否|有没有|了?吗|查(询|看)?");
    private static final Pattern REFUND_OR_COMPLAINT = Pattern.compile("退款|退费|投诉|申诉");
    private static final Pattern REFUNDED_ORDER = Pattern.compile("已退款订单|已退款的订单|退款审核中的订单");
    private static final Pattern PROCEDURE = Pattern.compile("(怎么(?!样|查|看)|如何(?!查|看)|哪里|在哪|能否|能不能|可以).{0,16}(取消|退款|退费|投诉|申诉|付款|支付|充值)|"
            + "(取消|退款|退费|投诉|申诉|付款|支付|充值).{0,12}(怎么办|怎么(?!样)|如何|入口|流程|规则|方式|失败|不了)");
    private static final Pattern ORDER_NUMBER = Pattern.compile(
            "(?i)(?<![a-z0-9-])PF-[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}(?![a-z0-9-])");
    private static final Pattern ORDER_REFERENCE = Pattern.compile("(?i)(?<![a-z0-9-])PF[-－][a-z0-9-]*");

    private AssistantRouting() {
    }

    public static Intent intent(String message, Long orderId) {
        if (urgent(message) || PROCEDURE.matcher(message).find()) {
            return Intent.BUSINESS_GUIDANCE;
        }
        // Refund/complaint progress is not the order's status.
        if (REFUND_OR_COMPLAINT.matcher(message).find()
                && !REFUNDED_ORDER.matcher(message).find()) {
            return Intent.BUSINESS_GUIDANCE;
        }
        if (ORDER_REFERENCE.matcher(message.strip()).matches()
                || ORDER_REFERENCE.matcher(message).find() && STATUS.matcher(message).find()
                || ORDER.matcher(message).find() && (STATUS.matcher(message).find()
                    || message.strip().matches("(我的|这笔|那笔)?(订单|预约|预订)[？?。]?"))
                || orderId != null && (message.strip().matches("(现在|目前|进展|状态|进度)[呢？?。]*")
                    || message.matches(".*(什么状态|进度如何|到哪[了儿]).*"))) {
            return Intent.ORDER_STATUS;
        }
        return BUSINESS.matcher(message).find() ? Intent.BUSINESS_GUIDANCE : Intent.FAQ;
    }

    public static List<String> orderNumbers(String message) {
        return ORDER_NUMBER.matcher(message).results()
                .map(match -> "PF-" + match.group().substring(3).toLowerCase(Locale.ROOT))
                .distinct().toList();
    }

    public static boolean invalidOrderNumber(String message) {
        return ORDER_REFERENCE.matcher(message).results().anyMatch(match -> !ORDER_NUMBER.matcher(match.group()).matches());
    }

    public static boolean urgent(String message) {
        return URGENT.matcher(message).find();
    }

    public static String guidance(String message) {
        if (urgent(message)) {
            return "请立即联系机构和值班兽医。紧急情况请电话联系附近的动物医院。";
        }
        if (message.contains("投诉") || message.contains("申诉")) {
            return "请在订单详情的投诉入口提交说明，平台会按工单处理。";
        }
        if (message.contains("退款") || message.contains("退费") || message.contains("取消")) {
            return "请在订单详情查看取消或申请退款入口，实际可办理操作及退款金额以页面为准。";
        }
        return "请在订单详情或模拟钱包页面办理，并以页面显示的订单状态为准。";
    }
}
