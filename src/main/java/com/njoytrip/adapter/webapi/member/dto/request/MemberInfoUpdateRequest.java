package com.njoytrip.adapter.webapi.member.dto.request;

import jakarta.validation.constraints.Size;

public record MemberInfoUpdateRequest(@Size(min = 2, max = 20) String nickname, String imageUrl) {
}
