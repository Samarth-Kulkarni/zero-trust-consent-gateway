package com.zerotrust.gateway.service;

public interface AuthorizationClient {
    boolean check(String user, String relation, String object);
    boolean writeTuple(String user, String relation, String object);
    boolean deleteTuple(String user, String relation, String object);
}
