package cn.onlinechat.model;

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
