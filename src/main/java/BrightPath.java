import db.ConnectionFactory;
import db.DatabaseConfig;
import db.DatabaseInitializer;
import db.InitializationReport;
import notes.ProgressNoteStore;
import reports.BillingStatements;
import reports.BusinessQuestions;
import reports.ReportRunner;
import reports.ResultTable;
import seed.SeedLoader;
import seed.SeedReport;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.logging.Level;
import java.util.logging.Logger;

public class BrightPath {

    private static final Logger LOGGER = Logger.getLogger(BrightPath.class.getName());
    private static final int FAILURE_EXIT_CODE = 1;
    private static final String SCHEMA_SCRIPT = "db/schema.sql";
    private static final String APPLICATION_SCHEMA = "public";
    private static final String PROGRESS_NOTES_FOLDER = "progress-notes";
    // The brief fixes "today" as 2025-02-28, so "last month" is February 2025.
    private static final YearMonth LAST_MONTH = YearMonth.of(2025, 2);
    private static final int SLIPPING_THRESHOLD = 2;
    private static final String DISPUTED_STUDENT = "Abena Osei";
    private static final String DISPUTED_SUBJECT = "Science";
    private static final LocalDate DISPUTED_SESSION_DATE = LocalDate.of(2025, 2, 19);
    private static final String RATE_STUDENT = "Kojo Mensah";
    private static final LocalDate RATE_DATE = LocalDate.of(2025, 2, 10);
    // Mrs Osei's family is billed across Abena's rate change, so their statement shows both rates.
    private static final String STATEMENT_FAMILY_EMAIL = "osei.g@example.com";

    // Any failure is logged with its cause and ends the run with a failure exit code, so a problem such
    // as a missing .env or a refused change is reported plainly rather than lost.
    public static void main(String[] args) {
        try {
            runAll();
        } catch (RuntimeException failure) {
            LOGGER.log(Level.SEVERE, "BrightPath stopped: " + failure.getMessage(), failure);
            System.exit(FAILURE_EXIT_CODE);
        }
    }

    private static void runAll() {
        ConnectionFactory connectionFactory =
                new ConnectionFactory(DatabaseConfig.fromEnvironment(), APPLICATION_SCHEMA);
        printSchemaReport(new DatabaseInitializer(connectionFactory, SCHEMA_SCRIPT).initialize());
        ProgressNoteStore noteStore = new ProgressNoteStore(Path.of(PROGRESS_NOTES_FOLDER));
        printSeedReport(new SeedLoader(connectionFactory, noteStore).load());
        ReportRunner reportRunner = new ReportRunner(connectionFactory);
        printAnswers(new BusinessQuestions(reportRunner));
        printBillingStatements(new BillingStatements(reportRunner));
    }

    private static void printBillingStatements(BillingStatements statements) {
        printAnswer("Billing statement for " + STATEMENT_FAMILY_EMAIL + ", " + LAST_MONTH,
                statements.statementFor(STATEMENT_FAMILY_EMAIL, LAST_MONTH));
        printAnswer("What each family owes, " + LAST_MONTH, statements.totalsFor(LAST_MONTH));
    }

    private static void printAnswers(BusinessQuestions questions) {
        printAnswer("1. Completed sessions per tutor, " + LAST_MONTH,
                questions.completedSessionsPerTutor(LAST_MONTH));
        printAnswer("2. Revenue by subject, " + LAST_MONTH, questions.revenueBySubject(LAST_MONTH));
        printAnswer("3. Students with " + SLIPPING_THRESHOLD + " or more cancelled or missed sessions, " + LAST_MONTH,
                questions.studentsSlippingOnAttendance(LAST_MONTH, SLIPPING_THRESHOLD));
        printAnswer("4. History of " + DISPUTED_STUDENT + "'s " + DISPUTED_SUBJECT + " session on "
                        + DISPUTED_SESSION_DATE,
                questions.sessionHistory(DISPUTED_STUDENT, DISPUTED_SUBJECT, DISPUTED_SESSION_DATE));
        printAnswer("5. " + RATE_STUDENT + "'s rate on " + RATE_DATE, questions.rateOn(RATE_STUDENT, RATE_DATE));
    }

    private static void printAnswer(String question, ResultTable answer) {
        System.out.println();
        System.out.println(question);
        System.out.println(answer.toText());
    }

    private static void printSchemaReport(InitializationReport report) {
        System.out.println("Tables created: " + report.createdTables());
        System.out.println("Tables already present: " + report.existingTables());
    }

    private static void printSeedReport(SeedReport report) {
        if (report.skipped()) {
            System.out.println("Seed data skipped: the database already holds sessions.");
            return;
        }
        System.out.println("Seed sessions loaded: " + report.loadedSessions());
        System.out.println("Progress notes written: " + report.writtenNotes());
        System.out.println("Seed rows rejected: " + report.rejectedRows().size());
        for (String rejectedRow : report.rejectedRows()) {
            System.out.println("  " + rejectedRow);
        }
    }
}