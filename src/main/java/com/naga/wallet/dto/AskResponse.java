package com.naga.wallet.dto;

import java.util.List;

public record AskResponse(String answer, long value, List<Long> transferIds) {}