package cn.onlinechat.exception;



/** 可直接回显给用户的表单校验错误。 */
public final class ValidationException extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(message);
    }
}
