package tn.fst.sms.cqrs.model;

import static org.axonframework.modelling.command.AggregateLifecycle.apply;

import java.util.Objects;

import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.spring.stereotype.Aggregate;
import tn.fst.sms.cqrs.commands.CreateCourseCommand;
import tn.fst.sms.cqrs.commands.UpdateCourseCommand;
import tn.fst.sms.cqrs.events.CourseCreatedEvent;
import tn.fst.sms.cqrs.events.CourseUpdatedEvent;

/**
 * Write side of the CQRS course model. Command handlers check the business rules and emit events;
 * the state is rebuilt from those events ({@link EventSourcingHandler}), never read from a table.
 */
@Aggregate
public class CourseAggregate {

	static final int MIN_CREDIT = 1;
	static final int MAX_CREDIT = 20;

	@AggregateIdentifier
	private String courseId;
	private String code;
	private String name;
	private int credit;
	private String description;

	protected CourseAggregate() {
		// Required by Axon to rebuild the aggregate from its events.
	}

	@CommandHandler
	public CourseAggregate(CreateCourseCommand command) {
		checkRules(command.getCode(), command.getName(), command.getCredit());
		apply(new CourseCreatedEvent(command.getCourseId(), command.getCode(), command.getName(),
				command.getCredit(), command.getDescription()));
	}

	@CommandHandler
	public void handle(UpdateCourseCommand command) {
		checkRules(command.getCode(), command.getName(), command.getCredit());
		boolean unchanged = Objects.equals(code, command.getCode()) && Objects.equals(name, command.getName())
				&& credit == command.getCredit() && Objects.equals(description, command.getDescription());
		if (unchanged) {
			// Nothing to record: an update that changes nothing produces no event.
			return;
		}
		apply(new CourseUpdatedEvent(courseId, command.getCode(), command.getName(), command.getCredit(),
				command.getDescription()));
	}

	@EventSourcingHandler
	public void on(CourseCreatedEvent event) {
		courseId = event.getCourseId();
		code = event.getCode();
		name = event.getName();
		credit = event.getCredit();
		description = event.getDescription();
	}

	@EventSourcingHandler
	public void on(CourseUpdatedEvent event) {
		code = event.getCode();
		name = event.getName();
		credit = event.getCredit();
		description = event.getDescription();
	}

	private static void checkRules(String code, String name, int credit) {
		if (code == null || code.isBlank()) {
			throw new IllegalArgumentException("A course needs a code");
		}
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("A course needs a name");
		}
		if (credit < MIN_CREDIT || credit > MAX_CREDIT) {
			throw new IllegalArgumentException(
					"Credits must be between " + MIN_CREDIT + " and " + MAX_CREDIT + ", got " + credit);
		}
	}
}
