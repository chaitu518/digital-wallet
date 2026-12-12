package com.naga.wallet.model;

public record IdempotencyRecord(String requestHash,String status,Integer responseCode,String responseBody) {}
