package cn.onlinechat.enums;

/** 搜索范围对应页面传入的小写参数，ALL 仍受当前账号访问权限的限制。 */
public enum SearchScope {
    ALL("all"), PUBLIC("public"), ROOM("room"), DM("dm");

    private final String value;

    SearchScope(String value) {
        this.value = value;
    }

    public String getValue() { return value; }

    public boolean includes(SearchScope scope) {
        return this == ALL || this == scope;
    }

    // 未指定范围或无法识别时，沿用页面默认的全部范围。
    public static SearchScope fromParameter(String value) {
        for (SearchScope scope : values()) {
            if (scope.value.equals(value)) return scope;
        }
        return ALL;
    }
}
