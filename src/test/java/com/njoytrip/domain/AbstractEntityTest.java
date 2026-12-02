package com.njoytrip.domain;

import static org.assertj.core.api.Assertions.*;

import org.hibernate.proxy.HibernateProxy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.MemberFixture;

import jakarta.persistence.EntityManager;

@DataJpaTest
@Import(NJoyTripTestConfiguration.class)
class AbstractEntityTest {

	@Autowired
	MemberRepository memberRepository;

	@Autowired
	EntityManager entityManager;

	static class OtherEntity extends AbstractEntity {
	}

	@Test
	void differentEntityClass() {
		Member member = MemberFixture.createMember();
		OtherEntity other = new OtherEntity();

		assertThat(member.equals(other)).isFalse();
	}

	@Test
	void sameInstance() {
		Member member = MemberFixture.createMember();

		assertThat(member.equals(member)).isTrue();
	}

	@Test
	void differentType() {
		Member member = MemberFixture.createMember();

		assertThat(member.equals(null)).isFalse();
		assertThat(member.equals("test")).isFalse();
	}

	@Test
	void differentId() {
		Member member1 = memberRepository.save(
			MemberFixture.createMember(
				MemberFixture.createOAuthIdentity("google1")
			)
		);

		Member member2 = memberRepository.save(
			MemberFixture.createMember(
				MemberFixture.createOAuthIdentity("google2")
			)
		);

		assertThat(member1.equals(member2)).isFalse();
	}

	@Test
	void transientEntityEquality() {
		Member member1 = MemberFixture.createMember();
		Member member2 = MemberFixture.createMember();

		assertThat(member1).isNotEqualTo(member2);
	}

	@Test
	void hashCodeConsistency() {
		Member member = MemberFixture.createMember();
		int hashCode = member.hashCode();

		assertThat(member.hashCode()).isEqualTo(hashCode);
	}

	@Test
	void proxyEquality() {
		Member member = memberRepository.save(
			MemberFixture.createMember()
		);

		entityManager.flush();
		entityManager.clear();

		Member proxy = entityManager.getReference(
			Member.class, member.getId()
		);

		assertThat(proxy).isInstanceOf(HibernateProxy.class);

		assertThat(member.equals(proxy)).isTrue();
		assertThat(proxy.equals(member)).isTrue();

		assertThat(proxy.hashCode())
			.isEqualTo(member.hashCode());
	}
}