package ua.fictionallibrary.digital_lib.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;
import ua.fictionallibrary.digital_lib.logging.implementations.ResourceMonitorServiceImpl;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ResourceMonitorServiceImplTest {

    private final ResourceMonitorServiceImpl service = new ResourceMonitorServiceImpl();
    private final Logger logger = (Logger) LoggerFactory.getLogger(ResourceMonitorServiceImpl.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Level previousLevel;

    @BeforeEach
    void attachAppender() {
        previousLevel = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        logger.detachAppender(appender);
        logger.setLevel(previousLevel);
    }

    private void update(String name, boolean bad) {
        ReflectionTestUtils.invokeMethod(service, "update", name, bad, "problem " + name, "recovered " + name);
    }

    private List<String> messages(Level level) {
        return appender.list.stream().filter(e -> e.getLevel() == level).map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    void check_measuresHeapAndDisks() {
        assertThatCode(service::check).doesNotThrowAnyException();

        assertThat(messages(Level.DEBUG)).singleElement().asString()
                .contains("heap after GC").contains("logs").contains("tmp");
    }

    @Test
    void alertsOnlyAfterThreeConsecutiveBadChecks_andOnlyOnce() {
        update("heap", true);
        update("heap", true);
        assertThat(messages(Level.WARN)).isEmpty();

        update("heap", true);
        update("heap", true);
        assertThat(messages(Level.WARN)).singleElement().asString().startsWith("problem heap");
    }

    @Test
    void goodCheck_resetsStreak() {
        update("heap", true);
        update("heap", true);
        update("heap", false);
        update("heap", true);
        update("heap", true);

        assertThat(messages(Level.WARN)).isEmpty();
        assertThat(messages(Level.INFO)).isEmpty();
    }

    @Test
    void recoveryIsLoggedOnlyAfterAnAlert_andAllowsANewAlert() {
        for (int i = 0; i < 3; i++) update("disk:tmp", true);
        update("disk:tmp", false);
        update("disk:tmp", false);

        assertThat(messages(Level.INFO)).containsExactly("recovered disk:tmp");

        for (int i = 0; i < 3; i++) update("disk:tmp", true);
        assertThat(messages(Level.WARN)).hasSize(2);
    }

    @Test
    void conditionsAreTrackedIndependently() {
        update("heap", true);
        update("heap", true);
        update("disk:logs", true);
        update("heap", true);

        assertThat(messages(Level.WARN)).singleElement().asString().startsWith("problem heap");
    }
}
