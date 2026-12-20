package com.njoytrip.application.chat;

public record ChatMessageProgress(long messageId, int attempt, String answer) {
}
