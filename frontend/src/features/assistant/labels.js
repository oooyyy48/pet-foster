export const intents = { FAQ: '常见问题', ORDER_STATUS: '订单状态', BUSINESS_GUIDANCE: '办理指引' }
export const runStatuses = { RUNNING: '处理中', SUCCESS: '已完成', DEGRADED: '已使用备用答复', FAILED: '处理失败' }
export const sessionStatuses = { ACTIVE: '进行中', CLOSED: '已关闭' }
export const failureNames = {
  MODEL_NOT_CONFIGURED: '模型未配置', MODEL_AUTHENTICATION: '模型鉴权失败', MODEL_TIMEOUT: '模型调用超时',
  MODEL_RATE_LIMIT: '模型限流', MODEL_UNAVAILABLE: '模型不可用', UNVERIFIED_MODEL_OUTPUT: '模型输出未通过校验',
  NO_KNOWLEDGE_MATCH: '未匹配到知识', CHECKPOINT_UNAVAILABLE: '检查点不可用', RECOVERY_UNAVAILABLE: '运行无法恢复',
  WORKFLOW_UNAVAILABLE: '工作流不可用',
}
export const modelStatuses = { DISABLED: '模型未启用', UNKNOWN: '暂无近期调用证据', READY: '可用', AVAILABLE: '可用', UNAVAILABLE: '不可用', HEALTHY: '正常', DEGRADED: '降级', NOT_CONFIGURED: '未配置' }
export const answerSources = {
  RULE_FAQ: '规则知识答复', MODEL_FAQ: '模型选条答复', NO_MATCH: '未找到匹配项',
  CLARIFICATION: '待用户补充或选单', ORDER_STATUS: '订单状态', GUIDANCE: '办理指引', WORKFLOW_FALLBACK: '工作流备用答复',
}
export const ratings = { HELPFUL: '有帮助', NOT_HELPFUL: '没解决' }
export const feedbackReasons = { OFF_TOPIC: '答非所问', MISSING_ENTRY: '没找到办理入口', INACCURATE: '信息不准确' }

export function assistantTime(value) {
  return value ? new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Shanghai' }).format(new Date(value)) : '—'
}

export function mergeMessages(current, newestFirst) {
  const items = new Map(current.map((item) => [item.id, item]))
  for (const item of newestFirst) items.set(item.id, item)
  return [...items.values()].sort((a, b) => BigInt(a.id) < BigInt(b.id) ? -1 : 1)
}
