package cn.onlinechat.model;

import cn.onlinechat.utils.TextUtils;

public final class Profile {
    private final String account;
    private final String name;
    private final String bio;
    private final String department;
    private final String phone;
    private final String email;

    public Profile(String account, String name, String bio, String department, String phone, String email) {
        this.account = account;
        this.name = name;
        this.bio = TextUtils.orEmpty(bio);
        this.department = TextUtils.orEmpty(department);
        this.phone = TextUtils.orEmpty(phone);
        this.email = TextUtils.orEmpty(email);
    }

    public String getAccount() { return account; }
    public String getName() { return name; }
    public String getBio() { return bio; }
    public String getDepartment() { return department; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
}
