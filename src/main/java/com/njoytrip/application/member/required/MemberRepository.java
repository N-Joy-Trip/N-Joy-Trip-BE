package com.njoytrip.application.member.required;

import java.util.Optional;

import org.springframework.data.repository.Repository;

import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.member.OAuthIdentity;

public interface MemberRepository extends Repository<Member, Long> {

	Member save(Member member);

	Optional<Member> findById(Long id);

	Optional<Member> findByNickname(Nickname nickname);

	Optional<Member> findByOauthIdentity(OAuthIdentity oAuthIdentity);


}
