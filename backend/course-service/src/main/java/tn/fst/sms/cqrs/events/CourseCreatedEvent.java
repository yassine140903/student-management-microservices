package tn.fst.sms.cqrs.events;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Event stored in Axon Server (the event store) and read by {@link tn.fst.sms.cqrs.model.CourseProjection}. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CourseCreatedEvent {

	private String courseId;
	private String code;
	private String name;
	private int credit;
	private String description;
}
