package com.katalan.cli;

import com.katalan.core.config.RunConfiguration;
import com.katalan.core.engine.KatalanEngine;
import com.katalan.core.model.ExecutionResult;
import com.katalan.core.model.TestSuite;
import com.katalan.core.engine.TestSuiteParser;
import com.katalan.reporting.HtmlReportGenerator;
import com.katalan.reporting.KatalonReportGenerator;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * katalan CLI - Command Line Interface for katalan Runner
 * 
 * Usage:
 *   katalan run -p /path/to/project -ts "Test Suites/MySuite"
 *   katalan run -tc /path/to/TestCase.groovy
 *   katalan run -p /path/to/project -ts "Test Suites/MySuite" --headless
 */
@Command(
    name = "katalan",
    mixinStandardHelpOptions = true,
    version = "katalan Runner ${version}", // Maven will replace ${version} via version provider
    versionProvider = KatalanCLI.VersionProvider.class,
    description = "Unofficial Katalon Test Runner - Execute Katalon automation scripts independently",
    subcommands = {
        KatalanCLI.RunCommand.class,
        KatalanCLI.InfoCommand.class
    }
)
public class KatalanCLI implements Callable<Integer> {
    
    /**
     * Version provider that reads from Maven-filtered version.properties
     */
    static class VersionProvider implements picocli.CommandLine.IVersionProvider {
        @Override
        public String[] getVersion() {
            return new String[]{com.katalan.core.Version.getFullVersion()};
        }
    }
    
    public static void main(String[] args) {
        int exitCode = new CommandLine(new KatalanCLI()).execute(args);
        System.exit(exitCode);
    }
    
    @Override
    public Integer call() {
        // Show help when called without subcommand
        CommandLine.usage(this, System.out);
        return 0;
    }
    
    /**
     * Run subcommand - Execute tests
     */
    @Command(
        name = "run",
        description = "Run test cases or test suites",
        mixinStandardHelpOptions = true
    )
    static class RunCommand implements Callable<Integer> {
        
        @Option(names = {"-p", "--project"}, description = "Path to Katalon project folder")
        private Path projectPath;
        
        @Option(names = {"-ts", "--test-suite"}, description = "Test suite to run (relative path from project)")
        private String testSuite;
        
        @Option(names = {"-tc", "--test-case"}, description = "Test case file(s) to run (.groovy)")
        private List<Path> testCases;
        
        @Option(names = {"--platform"}, description = "What to run against: chrome, firefox, edge, safari, android, ios", defaultValue = "chrome")
        private String platform;

        @Option(names = {"--headless"}, description = "Run browser in headless mode")
        private boolean headless;

        @Option(names = {"--insecure"}, description = "With --headless: present a regular Chrome User-Agent (and sec-ch-ua brands) instead of HeadlessChrome, for sites whose WAF blocks headless browsers")
        private boolean insecure;

        @Option(names = {"--user-agent"}, description = "Custom browser User-Agent string (Chrome)")
        private String userAgent;
        
        @Option(names = {"-r", "--report"}, description = "Report output folder", defaultValue = "reports")
        private Path reportPath;
        
        @Option(names = {"--screenshot-on-failure"}, description = "Take screenshot on test failure", defaultValue = "true")
        private boolean screenshotOnFailure;
        
        @Option(names = {"--screenshot-on-success"}, description = "Take screenshot on test success")
        private boolean screenshotOnSuccess;
        
        @Option(names = {"--retry"}, description = "Number of retries for failed tests", defaultValue = "0")
        private int retryCount;
        
        @Option(names = {"--fail-fast"}, description = "Stop execution on first failure")
        private boolean failFast;
        
        @Option(names = {"--timeout"}, description = "Implicit wait timeout in seconds", defaultValue = "30")
        private int timeout;
        
        @Option(names = {"--profile"}, description = "Execution profile name", defaultValue = "default")
        private String profile;
        
        @Option(names = {"--driver"}, description = "Path to WebDriver executable (chromedriver, geckodriver, etc.) - skips automatic download")
        private String driverPath;
        
        @Option(names = {"--remote-url"}, description = "Remote WebDriver URL (for Selenium Grid)")
        private String remoteUrl;
        
        @Option(names = {"--browser-path"}, description = "Custom browser binary path (e.g., Chrome/Chromium executable)")
        private String browserPath;

        @Option(names = {"--skip-custom-report"},
                description = "Skip third-party custom report exporters wired into Test Listeners "
                        + "(e.g. CSReport.exportKatalonReports) so only katalan's own report is produced. "
                        + "Can also be set with skipCustomReport=true in katalan.properties")
        private boolean skipCustomReport;

        @Option(names = {"--device-id", "--udid"}, description = "Mobile device UDID/serial to attach to (auto-detected from 'adb devices' if omitted and exactly one is connected)")
        private String deviceId;

        @Option(names = {"--platform-version"}, description = "Mobile OS version (e.g. 13)")
        private String platformVersion;

        @Option(names = {"--app"}, description = "Path to .apk/.ipa to install and launch for Mobile tests")
        private String appFile;

        @Option(names = {"--app-package"}, description = "Android package / iOS bundle id of an already-installed app to target")
        private String appPackage;

        @Option(names = {"--app-activity"}, description = "Android activity to launch (used with --app-package)")
        private String appActivity;

        @Option(names = {"--automation-name"}, description = "Appium automation engine (default: UiAutomator2 for Android, XCUITest for iOS)")
        private String automationName;

        @Option(names = {"--appium-url"}, description = "Use an already-running Appium server instead of auto-starting a local one")
        private String appiumUrl;

        @Option(names = {"--appium-port"}, description = "Port to use when auto-starting a local Appium server (0 = pick any free port)", defaultValue = "0")
        private int appiumPort;

        @Option(names = {"--reset"}, description = "Reset app state between Mobile sessions (default: noReset)")
        private boolean mobileReset;

        @Option(names = {"--full-reset"}, description = "Fully uninstall/reinstall the app for Mobile sessions")
        private boolean mobileFullReset;

        @Option(names = {"-v", "--verbose"}, description = "Enable verbose logging")
        private boolean verbose;

        @Option(names = {"--debug"}, description = "Enable DEBUG-level startup diagnostics (per-JAR, per-listener, memory snapshots)")
        private boolean debug;
        
        // Capture all unmatched options starting with -g_ for GlobalVariable overrides
        // Example: -g_nama_tester=John will set GlobalVariable.nama_tester = "John"
        // Options starting with -D become JVM system properties (like katalonc -Denv=UAT)
        // Example: -Dnama_tester=John makes System.getProperty('nama_tester') return "John"
        @CommandLine.Unmatched
        private List<String> unmatchedOptions;
        
        @Override
        public Integer call() {
            // Wire --debug BEFORE any engine/profiler code runs so the flag is
            // visible from the very first StartupProfiler instance created in
            // the KatalanEngine constructor.
            if (debug) {
                com.katalan.core.engine.StartupProfiler.setDebugEnabled(true);
                enableDebugLogging();
                System.out.println("[DEBUG] Startup diagnostics enabled – DEBUG log level active");
            }

            printBanner();
            
            try {
                // Apply -D* parameters as System properties before any script is compiled/run
                applySystemPropertyOverrides();

                // Process GlobalVariable overrides from -g_* parameters
                // Save them to re-apply after engine initialization
                Map<String, Object> globalVarOverrides = processGlobalVariableOverrides();
                
                // Validate inputs
                if (testSuite == null && (testCases == null || testCases.isEmpty())) {
                    System.err.println("Error: Please specify either --test-suite or --test-case");
                    return 1;
                }
                
                // Build configuration
                RunConfiguration.Builder configBuilder = RunConfiguration.builder()
                        .browserType(parseBrowserType(platform))
                        .headless(headless)
                        .insecure(insecure)
                        .userAgent(userAgent)
                        .implicitWait(timeout)
                        .pageLoadTimeout(60)
                        .scriptTimeout(timeout)
                        .reportPath(reportPath)
                        .takeScreenshotOnFailure(screenshotOnFailure)
                        .takeScreenshotOnSuccess(screenshotOnSuccess)
                        .retryFailedTests(retryCount)
                        .failFast(failFast)
                        .executionProfile(profile)
                        .mobilePlatform("ios".equalsIgnoreCase(platform)
                                ? RunConfiguration.MobilePlatform.IOS : RunConfiguration.MobilePlatform.ANDROID)
                        .mobileNoReset(!mobileReset && !mobileFullReset)
                        .mobileFullReset(mobileFullReset)
                        .appiumServerPort(appiumPort);

                if (deviceId != null && !deviceId.isEmpty()) {
                    configBuilder.mobileDeviceId(deviceId);
                }
                if (platformVersion != null && !platformVersion.isEmpty()) {
                    configBuilder.mobilePlatformVersion(platformVersion);
                }
                if (appFile != null && !appFile.isEmpty()) {
                    configBuilder.mobileAppFile(appFile);
                }
                if (appPackage != null && !appPackage.isEmpty()) {
                    configBuilder.mobileAppPackage(appPackage);
                }
                if (appActivity != null && !appActivity.isEmpty()) {
                    configBuilder.mobileAppActivity(appActivity);
                }
                if (automationName != null && !automationName.isEmpty()) {
                    configBuilder.mobileAutomationName(automationName);
                }
                if (appiumUrl != null && !appiumUrl.isEmpty()) {
                    configBuilder.appiumServerUrl(appiumUrl);
                }
                
                // Set profile as system property so reports can access it
                if (profile != null && !profile.isEmpty()) {
                    System.setProperty("katalan.profile", profile);
                }
                
                // Set platform as system property so reports can access it
                if (platform != null && !platform.isEmpty()) {
                    System.setProperty("katalan.browser", platform);
                }
                
                // Set test suite name as system property so reports can access it
                if (testSuite != null && !testSuite.isEmpty()) {
                    System.setProperty("katalan.testSuite", testSuite);
                }
                
                // Default to current working directory if project path not specified
                if (projectPath == null) {
                    projectPath = java.nio.file.Paths.get(System.getProperty("user.dir"));
                }
                configBuilder.projectPath(projectPath);
                
                // Set custom driver path if provided (for CI/CD environments with corporate firewall)
                if (driverPath != null && !driverPath.isEmpty()) {
                    configBuilder.driverPath(driverPath);
                    System.out.println("🚗 Using custom driver path: " + driverPath);
                }
                
                if (remoteUrl != null && !remoteUrl.isEmpty()) {
                    configBuilder.useRemoteWebDriver(true)
                            .remoteWebDriverUrl(remoteUrl);
                }
                
                if (browserPath != null && !browserPath.isEmpty()) {
                    configBuilder.browserBinaryPath(browserPath);
                }
                
                RunConfiguration config = configBuilder.build();
                
                // Create engine. Its constructor already creates the ExecutionContext
                // (with the project path from config) and registers it via
                // ExecutionContext.setCurrent() - do NOT create/set a second one here.
                // A previous version of this code did exactly that, which silently
                // replaced the engine's context with an empty, orphaned one: every
                // subsequent ExecutionContext.getCurrent() call (object repository
                // lookups, global variables, mobile driver, ...) then saw a blank
                // context instead of the one engine.initialize() actually populates.
                KatalanEngine engine = new KatalanEngine(config);

                // CRITICAL: Change working directory to project path BEFORE engine.initialize()
                // This ensures automation scripts that use relative file paths (new File("config.txt"))
                // write to the PROJECT directory, not the katalan jar's directory.
                // Save original to restore later.
                String originalUserDir = System.getProperty("user.dir");
                String newProjectDir = projectPath.toAbsolutePath().toString();
                System.setProperty("user.dir", newProjectDir);
                
                // ALSO change actual process working directory using native call via JNA
                // This is CRITICAL because Java's File class uses native getcwd(), not the property!
                try {
                    com.sun.jna.Native.setLastError(0);
                    int result;
                    
                    if (System.getProperty("os.name").toLowerCase().contains("win")) {
                        // Windows: use _chdir from msvcrt
                        com.sun.jna.NativeLibrary msvcrt = com.sun.jna.NativeLibrary.getInstance("msvcrt");
                        com.sun.jna.Function chdir = msvcrt.getFunction("_chdir");
                        result = (Integer) chdir.invoke(Integer.class, new Object[]{newProjectDir});
                    } else {
                        // Unix/Linux/Mac: use chdir from libc
                        com.sun.jna.NativeLibrary libc = com.sun.jna.NativeLibrary.getInstance("c");
                        com.sun.jna.Function chdir = libc.getFunction("chdir");
                        result = (Integer) chdir.invoke(Integer.class, new Object[]{newProjectDir});
                    }
                    
                    if (result == 0) {
                        System.out.println("✅ Native working directory changed to: " + newProjectDir);
                    } else {
                        System.err.println("⚠️  Warning: chdir() returned error code: " + result);
                    }
                } catch (Exception e) {
                    System.err.println("⚠️  Warning: Could not change native working directory: " + e.getMessage());
                    System.err.println("   Scripts using relative paths may write to katalan directory!");
                }
                
                // Decide whether project Test Listeners may run their own report exporter.
                // katalan.properties first, then let an explicit CLI flag win over it.
                com.katalan.core.config.CustomReportConfig.loadFrom(projectPath);
                com.katalan.core.config.FailureDiagnosticsConfig.loadFrom(projectPath);
                if (com.katalan.core.config.FailureDiagnosticsConfig.isEnabled()) {
                    com.katalan.core.diagnostics.FailureDiagnostics.startCpuSampler();
                }
                if (skipCustomReport) {
                    com.katalan.core.config.CustomReportConfig.setSkipCustomReport(true);
                }
                if (com.katalan.core.config.CustomReportConfig.isSkipCustomReport()) {
                    System.out.println("📄 Custom report exporters disabled - katalan report only");
                }

                try {
                    // Initialize
                    System.out.println("🚀 Initializing katalan Engine...");
                    System.out.println("📁 Working directory set to: " + projectPath.toAbsolutePath());
                    engine.initialize();
                    
                    // Re-apply GlobalVariable overrides AFTER profile is loaded
                    // This ensures CLI parameters take precedence over profile values
                    if (!globalVarOverrides.isEmpty()) {
                        System.out.println("\n🔄 Re-applying GlobalVariable overrides after profile load...");
                        applyGlobalVariableOverrides(globalVarOverrides);
                        System.out.println("✅ " + globalVarOverrides.size() + " override(s) applied\n");
                    }
                    
                    ExecutionResult result;
                    
                    if (testSuite != null) {
                        // Run test suite
                        System.out.println("📋 Running test suite: " + testSuite);
                        Path suitePath = resolveSuitePath(projectPath, testSuite);
                        result = engine.executeTestSuite(suitePath);
                    } else {
                        // Run test cases
                        System.out.println("📋 Running " + testCases.size() + " test case(s)...");
                        TestSuiteParser parser = new TestSuiteParser(projectPath);
                        TestSuite suite = parser.createSuiteFromTestCases("CLI Test Suite", testCases);
                        result = engine.executeTestSuite(suite);
                    }
                    
                    // Generate full Katalon-style report (HTML/CSV/logs).
                    // Engine already pre-created the folder + execution.properties
                    // before @AfterTestSuite listeners; here we fill in the rest.
                    System.out.println("\n📊 Generating HTML report...");
                    KatalonReportGenerator katalanReporter = new KatalonReportGenerator(projectPath);
                    Path generatedReportPath = katalanReporter.generateReport(result);
                    System.out.println("📁 Report generated at: " + generatedReportPath.toAbsolutePath());
                    
                    // Also generate simple report at specified path for backwards compatibility
                    if (reportPath != null && !reportPath.toString().equals("reports")) {
                        HtmlReportGenerator reportGenerator = new HtmlReportGenerator(reportPath);
                        reportGenerator.generateReport(result);
                    }
                    
                    // Print summary
                    printSummary(result, generatedReportPath);
                    
                    // Return exit code based on results
                    if (result.getTotalTests() == 0) {
                        System.err.println("❌ No test cases were executed (0 tests) - treating as failure");
                        return 1;
                    }
                    return result.getFailedTests() > 0 || result.getErrorTests() > 0 ? 1 : 0;
                    
                } finally {
                    try {
                        // Restore original working directory
                        System.setProperty("user.dir", originalUserDir);
                        engine.shutdown();
                    } finally {
                        // Clear thread ExecutionContext so future runs start clean
                        com.katalan.core.context.ExecutionContext.clearCurrent();
                    }
                }
                
            } catch (Exception e) {
                System.err.println("❌ Error: " + e.getMessage());
                if (verbose) {
                    e.printStackTrace();
                }
                return 1;
            }
        }
        
        /**
         * Resolve test suite path with multiple fallback strategies
         */
        private Path resolveSuitePath(Path projectPath, String testSuite) throws IOException {
            // Try different path combinations
            Path[] candidates = new Path[] {
                // 1. Direct path with .ts extension
                projectPath.resolve(testSuite + ".ts"),
                // 2. Direct path as-is (maybe already has extension)
                projectPath.resolve(testSuite),
                // 3. Under Test Suites folder with .ts
                projectPath.resolve("Test Suites").resolve(testSuite + ".ts"),
                // 4. Under Test Suites folder as-is
                projectPath.resolve("Test Suites").resolve(testSuite),
                // 5. If testSuite starts with "Test Suites/", don't duplicate
                testSuite.startsWith("Test Suites/") || testSuite.startsWith("Test Suites\\") 
                    ? projectPath.resolve(testSuite.substring("Test Suites/".length()) + ".ts")
                    : null,
            };
            
            for (Path candidate : candidates) {
                if (candidate != null && Files.exists(candidate)) {
                    return candidate;
                }
            }
            
            // If nothing found, return the most likely path for better error message
            Path defaultPath = projectPath.resolve(testSuite);
            if (!testSuite.endsWith(".ts")) {
                defaultPath = projectPath.resolve(testSuite + ".ts");
            }
            throw new IOException("Test suite not found: " + testSuite + 
                "\nSearched in: " + projectPath.resolve("Test Suites"));
        }
        
        /**
         * Programmatically lower the Logback log level for the {@code com.katalan}
         * package to DEBUG and remove the INFO threshold gate on the CONSOLE
         * appender so debug lines reach the terminal.
         *
         * <p>Uses the Logback classic API which is already on the classpath.
         * Falls back gracefully if the ILoggerFactory is not a Logback
         * LoggerContext (e.g. during unit tests with a different SLF4J binding).</p>
         */
        private static void enableDebugLogging() {
            try {
                org.slf4j.ILoggerFactory factory = org.slf4j.LoggerFactory.getILoggerFactory();
                if (!(factory instanceof ch.qos.logback.classic.LoggerContext)) {
                    return; // not Logback – nothing to do
                }
                ch.qos.logback.classic.LoggerContext ctx =
                        (ch.qos.logback.classic.LoggerContext) factory;

                // Lower com.katalan package to DEBUG
                ctx.getLogger("com.katalan").setLevel(ch.qos.logback.classic.Level.DEBUG);

                // Remove the INFO ThresholdFilter on the CONSOLE appender so
                // debug messages actually reach stdout.
                ch.qos.logback.classic.Logger root =
                        ctx.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
                java.util.Iterator<ch.qos.logback.core.Appender<ch.qos.logback.classic.spi.ILoggingEvent>>
                        it = root.iteratorForAppenders();
                while (it.hasNext()) {
                    ch.qos.logback.core.Appender<ch.qos.logback.classic.spi.ILoggingEvent> appender = it.next();
                    if ("CONSOLE".equals(appender.getName())) {
                        appender.clearAllFilters();
                        break;
                    }
                }
            } catch (Exception e) {
                System.err.println("Warning: could not enable debug logging: " + e.getMessage());
            }
        }

        private void printBanner() {
            String version = com.katalan.core.Version.getVersion();
            System.out.println();
            System.out.println("╔═══════════════════════════════════════════════════════════╗");
            System.out.println("║                                                           ║");
            System.out.println(String.format("║   🧪 KATALAN RUNNER v%-33s║", version));
            System.out.println("║   Unofficial Katalon Test Runner                          ║");
            System.out.println("║                                                           ║");
            System.out.println("╚═══════════════════════════════════════════════════════════╝");
            System.out.println();
        }
        
        /**
         * Apply System property overrides from CLI parameters, like katalonc -Dkey=value.
         * Supports format: -Dkey=value (and -Dkey, which sets an empty string like the JVM does)
         * Example: -Denv=UAT makes System.getProperty('env') return "UAT" in test scripts
         */
        private void applySystemPropertyOverrides() {
            if (unmatchedOptions == null || unmatchedOptions.isEmpty()) {
                return;
            }

            for (String option : unmatchedOptions) {
                if (!option.startsWith("-D") || option.length() <= 2) {
                    continue;
                }
                String[] parts = option.substring(2).split("=", 2);
                String key = parts[0];
                String value = parts.length == 2 ? parts[1] : "";
                if (key.isEmpty()) {
                    System.err.println("⚠️  Warning: Invalid format for -D parameter: " + option);
                    System.err.println("    Expected format: -Dkey=value");
                    continue;
                }
                System.setProperty(key, value);
                System.out.println("📝 System.getProperty('" + key + "') = \"" + value + "\"");
            }
        }

        /**
         * Process GlobalVariable overrides from CLI parameters
         * Supports format: -g_variableName=value
         * Example: -g_nama_tester=John will set GlobalVariable.nama_tester = "John"
         * 
         * @return Map of variable names to values for re-application after profile load
         */
        private Map<String, Object> processGlobalVariableOverrides() {
            Map<String, Object> overrides = new java.util.HashMap<>();
            
            if (unmatchedOptions == null || unmatchedOptions.isEmpty()) {
                return overrides;
            }
            
            for (String option : unmatchedOptions) {
                // Check if it starts with -g_
                if (option.startsWith("-g_")) {
                    String withoutPrefix = option.substring(3); // Remove "-g_"
                    
                    // Split by = to get variable name and value
                    String[] parts = withoutPrefix.split("=", 2);
                    if (parts.length == 2) {
                        String variableName = parts[0];
                        String value = parts[1];
                        
                        // Save for later re-application
                        overrides.put(variableName, value);
                        System.out.println("📝 GlobalVariable." + variableName + " = \"" + value + "\" (will be applied after profile load)");
                    } else {
                        System.err.println("⚠️  Warning: Invalid format for -g_ parameter: " + option);
                        System.err.println("    Expected format: -g_variableName=value");
                    }
                }
            }
            
            if (!overrides.isEmpty()) {
                System.out.println("📦 Collected " + overrides.size() + " GlobalVariable override(s)\n");
            }
            
            return overrides;
        }
        
        /**
         * Apply GlobalVariable overrides using reflection
         * Called AFTER profile is loaded to ensure CLI values take precedence
         */
        private void applyGlobalVariableOverrides(Map<String, Object> overrides) {
            if (overrides == null || overrides.isEmpty()) {
                return;
            }
            
            int successCount = 0;
            for (Map.Entry<String, Object> entry : overrides.entrySet()) {
                String variableName = entry.getKey();
                Object rawValue = entry.getValue();

                try {
                    // CLI overrides always arrive as raw strings. Follow the type the profile
                    // declared for that variable (e.g. "-g_statusLogin=0" stays Integer 0 when the
                    // profile has a numeric 0, so GlobalVariable.statusLogin == 0 still works).
                    // Variables the profile does not declare stay Strings: guessing from the text
                    // turned user IDs like "9997751" into Integers and broke WebUI.setText().
                    Object value = rawValue;
                    if (rawValue instanceof String) {
                        Object declared = com.katalan.core.compat.GlobalVariable.exists(variableName)
                                ? com.katalan.core.compat.GlobalVariable.get(variableName)
                                : null;
                        value = com.katalan.core.engine.GlobalVariableLoader.coerceOverride((String) rawValue, declared);
                    }

                    // Use GlobalVariable.set() which stores in dynamic map AND tries to set static field
                    com.katalan.core.compat.GlobalVariable.set(variableName, value);

                    System.out.println("  ✓ GlobalVariable." + variableName + " = \"" + value + "\"");
                    successCount++;
                } catch (Exception e) {
                    System.err.println("  ⚠️  Warning: Failed to set GlobalVariable." + variableName + ": " + e.getMessage());
                }
            }
        }
        
        /**
         * Convert string value to appropriate type based on field type
         */
        private Object convertValue(String value, Class<?> targetType) {
            if (targetType == String.class) {
                return value;
            } else if (targetType == int.class || targetType == Integer.class) {
                return Integer.parseInt(value);
            } else if (targetType == long.class || targetType == Long.class) {
                return Long.parseLong(value);
            } else if (targetType == double.class || targetType == Double.class) {
                return Double.parseDouble(value);
            } else if (targetType == boolean.class || targetType == Boolean.class) {
                return Boolean.parseBoolean(value);
            } else {
                // Default: return as String
                return value;
            }
        }
        
        private void printSummary(ExecutionResult result, Path generatedReportPath) {
            System.out.println();
            System.out.println("╔═══════════════════════════════════════════════════════════╗");
            System.out.println("║                    EXECUTION SUMMARY                      ║");
            System.out.println("╠═══════════════════════════════════════════════════════════╣");
            System.out.printf("║  Total Tests:    %-40d║%n", result.getTotalTests());
            System.out.printf("║  ✅ Passed:      %-40d║%n", result.getPassedTests());
            System.out.printf("║  ❌ Failed:      %-40d║%n", result.getFailedTests());
            System.out.printf("║  💥 Errors:      %-40d║%n", result.getErrorTests());
            System.out.printf("║  ⏭️ Skipped:     %-40d║%n", result.getSkippedTests());
            System.out.printf("║  Pass Rate:      %-40.1f%%║%n", result.getPassRate());
            System.out.printf("║  Duration:       %-40s║%n", formatDuration(result.getDuration().toMillis()));
            System.out.println("╠═══════════════════════════════════════════════════════════╣");
            // Show the Katalon-style report path (truncate if too long)
            String reportDisplayPath = generatedReportPath.toString();
            if (reportDisplayPath.length() > 38) {
                reportDisplayPath = "..." + reportDisplayPath.substring(reportDisplayPath.length() - 35);
            }
            System.out.printf("║  Report:         %-40s║%n", reportDisplayPath);
            System.out.println("╚═══════════════════════════════════════════════════════════╝");
            System.out.println();
            
            if (result.getFailedTests() > 0 || result.getErrorTests() > 0) {
                System.out.println("❌ Some tests failed!");
            } else {
                System.out.println("✅ All tests passed!");
            }
        }
        
        private String formatDuration(long millis) {
            long seconds = millis / 1000;
            long ms = millis % 1000;
            
            if (seconds < 60) {
                return String.format("%d.%03ds", seconds, ms);
            }
            
            long minutes = seconds / 60;
            seconds = seconds % 60;
            
            if (minutes < 60) {
               return String.format("%dm %ds", minutes, seconds);
            }
            
            long hours = minutes / 60;
            minutes = minutes % 60;
            return String.format("%dh %dm %ds", hours, minutes, seconds);
        }
        
        private RunConfiguration.BrowserType parseBrowserType(String browser) {
            switch (browser.toLowerCase()) {
                case "firefox":
                    return RunConfiguration.BrowserType.FIREFOX;
                case "edge":
                    return RunConfiguration.BrowserType.EDGE;
                case "safari":
                    return RunConfiguration.BrowserType.SAFARI;
                case "chrome":
                default:
                    return RunConfiguration.BrowserType.CHROME;
            }
        }
    }
    
    /**
     * Info subcommand - Show system info
     */
    @Command(
        name = "info",
        description = "Show system and environment information"
    )
    static class InfoCommand implements Callable<Integer> {
        
        @Override
        public Integer call() {
            System.out.println();
            System.out.println("╔═══════════════════════════════════════════════════════════╗");
            System.out.println("║                   KATALAN SYSTEM INFO                     ║");
            System.out.println("╚═══════════════════════════════════════════════════════════╝");
            System.out.println();
            System.out.println("katalan Version:   " + com.katalan.core.Version.getVersion());
            System.out.println("Java Version:      " + System.getProperty("java.version"));
            System.out.println("Java Home:         " + System.getProperty("java.home"));
            System.out.println("OS Name:           " + System.getProperty("os.name"));
            System.out.println("OS Version:        " + System.getProperty("os.version"));
            System.out.println("OS Arch:           " + System.getProperty("os.arch"));
            System.out.println("User Home:         " + System.getProperty("user.home"));
            System.out.println("Working Dir:       " + System.getProperty("user.dir"));
            System.out.println();
            
            return 0;
        }
    }
}
