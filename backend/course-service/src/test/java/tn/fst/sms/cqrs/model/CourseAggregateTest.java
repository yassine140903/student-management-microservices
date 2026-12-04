package tn.fst.sms.cqrs.model;

import org.axonframework.test.aggregate.AggregateTestFixture;
import org.axonframework.test.aggregate.FixtureConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.fst.sms.cqrs.commands.CreateCourseCommand;
import tn.fst.sms.cqrs.commands.UpdateCourseCommand;
import tn.fst.sms.cqrs.events.CourseCreatedEvent;
import tn.fst.sms.cqrs.events.CourseUpdatedEvent;

/** Given past events, when a command arrives, then these events (or this exception) are expected. */
class CourseAggregateTest {

	private static final String ID = "course-1";

	private FixtureConfiguration<CourseAggregate> fixture;

	@BeforeEach
	void setUp() {
		fixture = new AggregateTestFixture<>(CourseAggregate.class);
	}

	@Test
	void createCommandEmitsCourseCreatedEvent() {
		fixture.givenNoPriorActivity()
				.when(new CreateCourseCommand(ID, "GL501", "Architecture des composants", 4, "Microservices"))
				.expectSuccessfulHandlerExecution()
				.expectEvents(new CourseCreatedEvent(ID, "GL501", "Architecture des composants", 4, "Microservices"));
	}

	@Test
	void createCommandWithInvalidCreditsIsRejected() {
		fixture.givenNoPriorActivity()
				.when(new CreateCourseCommand(ID, "GL501", "Architecture des composants", 0, null))
				.expectException(IllegalArgumentException.class)
				.expectExceptionMessage("Credits must be between 1 and 20, got 0")
				.expectNoEvents();
	}

	@Test
	void createCommandWithoutCodeIsRejected() {
		fixture.givenNoPriorActivity()
				.when(new CreateCourseCommand(ID, " ", "Architecture des composants", 4, null))
				.expectException(IllegalArgumentException.class)
				.expectNoEvents();
	}

	@Test
	void updateCommandEmitsCourseUpdatedEvent() {
		fixture.given(new CourseCreatedEvent(ID, "GL501", "Architecture des composants", 4, "Microservices"))
				.when(new UpdateCourseCommand(ID, "GL501", "Architecture des composants", 5, "Microservices + CQRS"))
				.expectSuccessfulHandlerExecution()
				.expectEvents(new CourseUpdatedEvent(ID, "GL501", "Architecture des composants", 5,
						"Microservices + CQRS"));
	}

	@Test
	void updateIsCheckedAgainstTheStateRebuiltFromAllPastEvents() {
		// The second event changed the credits to 5: sending 5 again changes nothing, so no new event.
		fixture.given(
						new CourseCreatedEvent(ID, "GL501", "Architecture des composants", 4, "Microservices"),
						new CourseUpdatedEvent(ID, "GL501", "Architecture des composants", 5, "Microservices"))
				.when(new UpdateCourseCommand(ID, "GL501", "Architecture des composants", 5, "Microservices"))
				.expectSuccessfulHandlerExecution()
				.expectNoEvents();
	}

	@Test
	void updateWithInvalidCreditsIsRejected() {
		fixture.given(new CourseCreatedEvent(ID, "GL501", "Architecture des composants", 4, null))
				.when(new UpdateCourseCommand(ID, "GL501", "Architecture des composants", 21, null))
				.expectException(IllegalArgumentException.class)
				.expectNoEvents();
	}
}
