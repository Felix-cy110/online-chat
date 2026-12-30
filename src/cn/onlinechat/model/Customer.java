package cn.onlinechat.model;

/** 会话、成员列表和消息共用的用户身份。账号用于判断身份，姓名可由用户修改。 */
public final class Customer {
    private final String account;
    private final String name;

    public Customer(String account, String name) {
        this.account = account;
        this.name = name;
    }

    public String getAccount() { return account; }
    public String getName() { return name; }
}
