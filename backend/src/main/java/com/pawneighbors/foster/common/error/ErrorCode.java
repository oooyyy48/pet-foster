package com.pawneighbors.foster.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "请求参数无效"),
    BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED, "手机号或密码错误"),
    INVALID_LOGIN(HttpStatus.UNAUTHORIZED, "账号、密码或身份不匹配。若邮箱或昵称重复，请用手机号登录。"),
    RECOVERY_UNAVAILABLE(HttpStatus.BAD_REQUEST, "恢复码无效，请核对后重试。"),
    RECOVERY_RATE_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "验证次数过多，请稍后重试。"),
    WRONG_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "当前密码不正确。"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "请登录后重试"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "没有访问权限"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "资源不存在"),
    PHONE_ALREADY_REGISTERED(HttpStatus.CONFLICT, "手机号已注册"),
    ACCOUNT_STATUS_CONFLICT(HttpStatus.CONFLICT, "账号状态不允许此操作"),
    INSTITUTION_HAS_ACTIVE_STAYS(HttpStatus.CONFLICT, "该机构还有已付款或照护中的订单，请先处理存量预约"),
    LOCATION_REVIEW_REQUIRED(HttpStatus.CONFLICT, "地址或点位须通过改址申请更新"),
    LOCATION_REVIEW_PENDING(HttpStatus.CONFLICT, "已有待审的改址申请"),
    LOCATION_CHANGE_HAS_OPEN_ORDERS(HttpStatus.CONFLICT, "机构还有未结束的预约，暂不能通过改址"),
    STATE_CONFLICT(HttpStatus.CONFLICT, "当前状态不允许此操作"),
    CAPACITY_CONFLICT(HttpStatus.CONFLICT, "容量不能低于已占数量"),
    SERVICE_NOT_BOOKABLE(HttpStatus.CONFLICT, "请先开放未来 30 天内的日容量，再启用套餐"),
    SERVICE_HAS_OPEN_ORDERS(HttpStatus.CONFLICT, "该套餐还有未结束的预约，暂不能归档"),
    FILE_SIZE_INVALID(HttpStatus.CONTENT_TOO_LARGE, "文件为空或超过上传限制"),
    FILE_TYPE_INVALID(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "文件格式不受支持"),
    NO_AVAILABILITY(HttpStatus.CONFLICT, "所选日期容量不足或未开放"),
    PET_STAY_OVERLAP(HttpStatus.CONFLICT, "这只宠物已有重叠的预约，请调整寄养日期"),
    QUOTE_CHANGED(HttpStatus.CONFLICT, "价格或退款规则已更新，请重新获取并确认报价"),
    CONFIRMATION_EXPIRED(HttpStatus.CONFLICT, "接单期限已过，请刷新预约"),
    INVALID_RENEWAL(HttpStatus.CONFLICT, "续住须沿用原套餐和宠物，并从原离店日开始"),
    INSUFFICIENT_BALANCE(HttpStatus.CONFLICT, "模拟钱包余额不足"),
    PAYMENT_EXPIRED(HttpStatus.CONFLICT, "支付期限已过"),
    REQUEST_CONFLICT(HttpStatus.CONFLICT, "请求编号对应的参数不一致"),
    AMOUNT_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "金额超出允许范围"),
    REFUND_NOT_AVAILABLE(HttpStatus.CONFLICT, "订单没有可退金额"),
    SETTING_VERSION_CONFLICT(HttpStatus.CONFLICT, "平台参数版本已更新"),
    ASSISTANT_BUSY(HttpStatus.CONFLICT, "此会话正在处理另一条消息"),
    ASSISTANT_RATE_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "客服请求过于频繁，请稍后重试"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "服务暂时不可用");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }
}
