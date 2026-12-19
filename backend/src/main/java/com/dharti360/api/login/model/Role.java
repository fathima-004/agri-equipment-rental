package com.dharti360.api.login.model;

public enum Role {
    FARMER, SARPANCH, OPERATOR, STAFF, ADMIN;

    public boolean canSelfRegister() {
        return this == FARMER || this == SARPANCH || this == OPERATOR;
    }
}
