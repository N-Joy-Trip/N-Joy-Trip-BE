package com.njoytrip.domain;

import java.util.Objects;

import org.hibernate.proxy.HibernateProxy;

import jakarta.annotation.Nullable;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.ToString;

@MappedSuperclass
@Getter
@ToString
public abstract class AbstractEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Nullable
	private Long id;

	@Override
	public final boolean equals(Object o) {
		if (this == o)
			return true;
		if (!(o instanceof AbstractEntity that))
			return false;
		if (getEntityClass(this) != getEntityClass(that))
			return false;

		return getId() != null && Objects.equals(getId(), that.getId());
	}

	@Override
	public final int hashCode() {
		return getEntityClass(this).hashCode();
	}

	private static Class<?> getEntityClass(AbstractEntity entity) {
		return entity instanceof HibernateProxy proxy
			? proxy.getHibernateLazyInitializer().getPersistentClass()
			: entity.getClass();
	}
}