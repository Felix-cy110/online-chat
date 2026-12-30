package cn.onlinechat.enums;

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

    public static SearchScope fromParameter(String value) {
        for (SearchScope scope : values()) {
            if (scope.value.equals(value)) return scope;
        }
        return ALL;
    }
}
