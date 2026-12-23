package cn.onlinechat.model;

public final class Profile {
    public final String account;
    public final String name;
    public final String bio;
    public final String department;
    public final String phone;
    public final String email;

    public Profile(String account, String name, String bio, String department, String phone, String email) {
        this.account = account;
        this.name = name;
        this.bio = bio == null ? "" : bio;
        this.department = department == null ? "" : department;
        this.phone = phone == null ? "" : phone;
        this.email = email == null ? "" : email;
    }
}
