package tn.fst.sms.cqrs.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Read model of the CQRS side, written only by {@link CourseProjection}. */
@Entity
@Table(name = "cqrs_course_view")
public class CourseView {

	@Id
	private String courseId;
	private String code;
	private String name;
	private int credit;
	@Column(length = 1000)
	private String description;

	protected CourseView() {
	}

	public CourseView(String courseId, String code, String name, int credit, String description) {
		this.courseId = courseId;
		this.code = code;
		this.name = name;
		this.credit = credit;
		this.description = description;
	}

	public String getCourseId() {
		return courseId;
	}

	public String getCode() {
		return code;
	}

	public String getName() {
		return name;
	}

	public int getCredit() {
		return credit;
	}

	public String getDescription() {
		return description;
	}

	public void update(String code, String name, int credit, String description) {
		this.code = code;
		this.name = name;
		this.credit = credit;
		this.description = description;
	}
}
