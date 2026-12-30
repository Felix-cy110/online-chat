package cn.onlinechat.enums;

/** 一次加入申请的处理结果。只有 SUBMITTED 表示这次写入了待审批申请。 */
public enum ApplyOutcome {
    SUBMITTED, ALREADY_MEMBER, ALREADY_PENDING, NOT_FOUND, CLOSED
}
