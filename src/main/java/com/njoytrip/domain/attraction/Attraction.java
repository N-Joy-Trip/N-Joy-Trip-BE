package com.njoytrip.domain.attraction;

import static java.util.Objects.requireNonNull;

import com.njoytrip.domain.BaseEntity;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.Image;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(
	name = "attraction",
	uniqueConstraints = @UniqueConstraint(
		name = "uk_attraction_content_id", columnNames = "content_id"
	)
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Attraction extends BaseEntity {

	@Column(name = "content_id", length = 30)
	private String contentId;

	@Column(nullable = false, length = 200)
	private String name;

	@Embedded
	@AttributeOverride(name = "url", column = @Column(name = "image_url", length = 2048))
	private Image image;

	@Lob
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private AttractionType type;

	@Embedded
	private Coordinate coordinate;

	@Column(nullable = false, length = 500)
	private String address;

	@Embedded
	private OperatingInfo operatingInfo;

	public static Attraction create(String contentId, String name, String description, Image image,
		AttractionType type, Coordinate coordinate, String address, OperatingInfo operatingInfo) {
		Attraction attraction = new Attraction();
		attraction.contentId = contentId;
		attraction.updateInfo(name, description, image, type, coordinate, address, operatingInfo);
		return attraction;
	}

	public void updateInfo(String name, String description, Image image, AttractionType type,
		Coordinate coordinate, String address, OperatingInfo operatingInfo) {
		this.name = requireNonNull(name).strip();
		this.description = description;
		this.image = image;
		this.type = requireNonNull(type);
		this.coordinate = requireNonNull(coordinate);
		this.address = requireNonNull(address);
		this.operatingInfo = requireNonNull(operatingInfo);
	}

}
