package tn.fst.sms.cqrs.commands;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.axonframework.modelling.command.TargetAggregateIdentifier;

/** Command handled by {@link tn.fst.sms.cqrs.model.CourseAggregate}. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateCourseCommand {

	@TargetAggregateIdentifier
	private String courseId;
	private String code;
	private String name;
	private int credit;
	private String description;
}
