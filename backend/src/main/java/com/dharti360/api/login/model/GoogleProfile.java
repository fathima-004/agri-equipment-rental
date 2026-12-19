package com.dharti360.api.login.model;

import java.io.Serializable;

public record GoogleProfile(String subject, String email, String name) implements Serializable {}
