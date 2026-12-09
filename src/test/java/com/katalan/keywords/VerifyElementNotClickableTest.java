package com.katalan.keywords;

import com.katalan.core.context.ExecutionContext;
import groovy.lang.Binding;
import groovy.lang.GroovyShell;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Calls the keyword from Groovy exactly like a Katalon script: WebUI.verifyElementNotClickable(to). */
class VerifyElementNotClickableTest {

    private static ChromeDriver driver;

    private static final String PAGE = "data:text/html,<html><body>"
            + "<button id='off' disabled>off</button><button id='on'>on</button></body></html>";

    @BeforeAll
    static void start() {
        try {
            ChromeOptions o = new ChromeOptions();
            o.addArguments("--headless=new");
            driver = new ChromeDriver(o);
            driver.get(PAGE);
        } catch (Exception e) {
            driver = null;
        }
        assumeTrue(driver != null, "Chrome not available");
    }

    @AfterAll
    static void stop() {
        if (driver != null) {
            driver.quit();
        }
    }

    private Object run(String call) {
        ExecutionContext ctx = new ExecutionContext();
        ctx.setWebDriver(driver);
        ExecutionContext.setCurrent(ctx);
        try {
            String script = "import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI\n"
                    + "import com.kms.katalon.core.model.FailureHandling\n"
                    + "import com.kms.katalon.core.testobject.TestObject\n"
                    + "import com.kms.katalon.core.testobject.ConditionType\n"
                    + "def to(String xp) { new TestObject().addProperty('xpath', ConditionType.EQUALS, xp) }\n"
                    + call;
            return new GroovyShell(new Binding()).evaluate(script);
        } finally {
            ExecutionContext.clearCurrent();
        }
    }

    @Test
    void oneArgOverloadPassesFastForDisabledElement() {
        long start = System.currentTimeMillis();
        assertEquals(true, run("WebUI.verifyElementNotClickable(to(\"//button[@id='off']\"))"));
        assertTrue(System.currentTimeMillis() - start < 5000, "must not wait for the timeout");
    }

    @Test
    void flowControlOverloadReturnsFalseForClickableElement() {
        assertEquals(false, run(
                "WebUI.verifyElementNotClickable(to(\"//button[@id='on']\"), FailureHandling.OPTIONAL)"));
    }

    @Test
    void oneArgOverloadFailsForClickableElement() {
        assertThrows(Throwable.class, () -> run("WebUI.verifyElementNotClickable(to(\"//button[@id='on']\"))"));
    }

    @Test
    void timeoutOverloadFailsWhenElementMissing() {
        assertEquals(false, run(
                "WebUI.verifyElementNotClickable(to(\"//button[@id='nope']\"), 1, FailureHandling.OPTIONAL)"));
    }
}
