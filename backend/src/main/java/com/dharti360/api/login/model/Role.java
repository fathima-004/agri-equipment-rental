package com.dharti360.api.login.model;

public enum Role {
    FARMER, SARPANCH, OPERATOR, STAFF, ADMIN;

    public String homePath() {
        return switch (this) {
            case FARMER -> "/farmer";
            case SARPANCH -> "/sarpanch";
            case OPERATOR -> "/operator";
            case STAFF -> "/staff";
            case ADMIN -> "/admin";
        };
    }

    public boolean canSelfRegister() {
        return this == FARMER || this == SARPANCH || this == OPERATOR;
    }
}
