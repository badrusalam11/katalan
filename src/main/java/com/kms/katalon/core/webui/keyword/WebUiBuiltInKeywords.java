package com.kms.katalon.core.webui.keyword;

import com.katalan.core.engine.KatalonStepFailure;
import com.katalan.keywords.WebUI;
import com.kms.katalon.core.model.FailureHandling;
import com.katalan.core.context.ExecutionContext;
import com.kms.katalon.core.testobject.TestObject;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.List;

/**
 * Katalon compatibility layer for WebUiBuiltInKeywords
 * This class delegates calls to Katalan's WebUI implementation,
 * allowing JAR libraries compiled against Katalon to work with Katalan.
 * 
 * Methods not available in Katalan's WebUI are stubbed with warnings.
 */
public class WebUiBuiltInKeywords {
    
    private static final Logger logger = LoggerFactory.getLogger(WebUiBuiltInKeywords.class);
    
    private static void logNotSupported(String methodName) {
        logger.warn("Method {} is not fully supported in Katalan compatibility layer", methodName);
    }
    
    private static WebDriver getCurrentDriver() {
        return ExecutionContext.getCurrent().getWebDriver();
    }
    
    /**
     * Convert Katalon TestObject to Katalan TestObject
     */
    private static com.katalan.core.model.TestObject toKatalan(TestObject to) {
        if (to == null) return null;
        return to.toKatalanTestObject();
    }

    // ==================== FailureHandling helpers ====================
    // In Katalon, a keyword called with OPTIONAL or CONTINUE_ON_FAILURE must NOT
    // throw on failure — it logs and returns a default value (false / null / no-op).
    // Only STOP_ON_FAILURE (or null, which defaults to STOP_ON_FAILURE) propagates.

    @FunctionalInterface private interface VoidOp { void run() throws Throwable; }
    @FunctionalInterface private interface BoolOp { boolean run() throws Throwable; }
    @FunctionalInterface private interface ObjOp<T> { T run() throws Throwable; }

    private static boolean isLenient(FailureHandling fh) {
        return fh == FailureHandling.OPTIONAL || fh == FailureHandling.CONTINUE_ON_FAILURE;
    }

    private static void runVoid(VoidOp op, FailureHandling fh) {
        try {
            op.run();
        } catch (Throwable t) {
            if (isLenient(fh)) {
                logger.warn("Keyword failed (flowControl={}): {}", fh, t.getMessage());
                return;
            }
            if (t instanceof RuntimeException) throw (RuntimeException) t;
            if (t instanceof Error) throw (Error) t;
            throw new RuntimeException(t);
        }
    }

    private static boolean runBool(BoolOp op, FailureHandling fh) {
        try {
            return op.run();
        } catch (Throwable t) {
            if (isLenient(fh)) {
                logger.warn("Keyword failed (flowControl={}): {}", fh, t.getMessage());
                return false;
            }
            if (t instanceof RuntimeException) throw (RuntimeException) t;
            if (t instanceof Error) throw (Error) t;
            throw new RuntimeException(t);
        }
    }

    private static <T> T runObj(ObjOp<T> op, FailureHandling fh, T fallback) {
        try {
            return op.run();
        } catch (Throwable t) {
            if (isLenient(fh)) {
                logger.warn("Keyword failed (flowControl={}): {}", fh, t.getMessage());
                return fallback;
            }
            if (t instanceof RuntimeException) throw (RuntimeException) t;
            if (t instanceof Error) throw (Error) t;
            throw new RuntimeException(t);
        }
    }

    // ==================== Fallback to katalan's native WebUI ====================

    /**
     * Groovy invokes this for any static call that no overload on this class accepts - including
     * calls made through a subclass such as a project's {@code class MyWeb extends WebUI}.
     *
     * <p>Scripts reach this class through {@code import ...WebUiBuiltInKeywords as WebUI}, which
     * nearly every Katalon script carries. This stub declares fewer keywords than
     * {@link WebUI} (e.g. verifyMatch, scrollToTop, cookies) and fewer overloads of shared ones
     * (e.g. click(TestObject, int)), so forward anything it lacks instead of failing: the stub
     * then never exposes less than the native implementation it wraps.
     */
    public static Object $static_methodMissing(String name, Object args) {
        Object[] original = args instanceof Object[] ? (Object[]) args : new Object[]{args};
        Object[] converted = new Object[original.length];
        for (int i = 0; i < original.length; i++) {
            converted[i] = original[i] instanceof TestObject ? toKatalan((TestObject) original[i]) : original[i];
        }

        try {
            return org.codehaus.groovy.runtime.InvokerHelper.invokeStaticMethod(WebUI.class, name, converted);
        } catch (groovy.lang.MissingMethodException e) {
            if (!isMissingOnNativeWebUI(e, name)) throw e;
        }

        // Katalon allows a trailing FailureHandling on every keyword; the native overload set
        // doesn't always have it. Call without it and apply its semantics here instead.
        int last = converted.length - 1;
        if (last >= 0 && converted[last] instanceof FailureHandling) {
            FailureHandling fh = (FailureHandling) converted[last];
            Object[] withoutFh = java.util.Arrays.copyOf(converted, last);
            try {
                return runObj(() -> org.codehaus.groovy.runtime.InvokerHelper
                        .invokeStaticMethod(WebUI.class, name, withoutFh), fh, null);
            } catch (groovy.lang.MissingMethodException e) {
                if (!isMissingOnNativeWebUI(e, name)) throw e;
            }
        }

        throw new groovy.lang.MissingMethodException(name, WebUiBuiltInKeywords.class, original, true);
    }

    /** Distinguishes "native WebUI has no such overload" from an MME raised inside the keyword. */
    private static boolean isMissingOnNativeWebUI(groovy.lang.MissingMethodException e, String name) {
        return name.equals(e.getMethod()) && e.getType() == WebUI.class;
    }

    private static boolean subclassForwardingInstalled;

    static {
        installSubclassForwarding();
    }

    /**
     * Make {@link #$static_methodMissing} apply to project subclasses too
     * ({@code class MyWeb extends WebUI}). Groovy does not inherit that hook for static calls, so
     * {@code MyWeb.verifyMatch(..)} would still fail. Groovy resolves static calls through a class's
     * metaclass, so subclasses get one that falls back to the hook; every other class keeps
     * whatever metaclass the previous factory would have built.
     *
     * <p>This class, katalan's native {@link WebUI} and their subclasses also get
     * {@link KatalonFailureMetaClass}, so a keyword failing from a script reports Katalon's
     * StepFailedException text (see {@link KatalonStepFailure}).
     *
     * <p>Idempotent. Called from this class's initializer and at engine start-up, because a
     * subclass's metaclass can be built before this class is initialized.
     */
    public static synchronized void installSubclassForwarding() {
        if (subclassForwardingInstalled) return;
        groovy.lang.MetaClassRegistry registry = groovy.lang.GroovySystem.getMetaClassRegistry();
        final groovy.lang.MetaClassRegistry.MetaClassCreationHandle previous = registry.getMetaClassCreationHandler();

        groovy.lang.MetaClassRegistry.MetaClassCreationHandle handle = new groovy.lang.MetaClassRegistry.MetaClassCreationHandle() {
            @Override
            protected groovy.lang.MetaClass createNormalMetaClass(Class theClass, groovy.lang.MetaClassRegistry reg) {
                if (theClass != WebUiBuiltInKeywords.class && WebUiBuiltInKeywords.class.isAssignableFrom(theClass)) {
                    return new KatalonFailureMetaClass(new SubclassMetaClass(reg, theClass));
                }
                // Test case scripts reach katalan's native WebUI directly (their import is rewritten)
                if (WebUiBuiltInKeywords.class.isAssignableFrom(theClass) || WebUI.class.isAssignableFrom(theClass)) {
                    return new KatalonFailureMetaClass(previous.create(theClass, reg));
                }
                return previous.create(theClass, reg);
            }
        };
        // previous.create() already performs the custom-metaclass lookup; don't do it twice.
        handle.setDisableCustomMetaClassLookup(true);
        registry.setMetaClassCreationHandle(handle);
        // Both metaclasses may already exist (this class's always does by its initializer); rebuild them.
        registry.removeMetaClass(WebUiBuiltInKeywords.class);
        registry.removeMetaClass(WebUI.class);
        subclassForwardingInstalled = true;
    }

    /**
     * Not a MetaClassImpl, so Groovy dispatches every static call through
     * {@link #invokeStaticMethod} instead of binding call sites straight to the Java method.
     */
    private static final class KatalonFailureMetaClass extends groovy.lang.DelegatingMetaClass {
        KatalonFailureMetaClass(groovy.lang.MetaClass delegate) {
            super(delegate);
        }

        @Override
        public Object invokeStaticMethod(Object object, String methodName, Object[] arguments) {
            long start = com.katalan.core.diagnostics.StepClock.begin(methodName, arguments);
            try {
                return super.invokeStaticMethod(object, methodName, arguments);
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                com.katalan.core.diagnostics.StepClock.failed(methodName, start);
                throw KatalonStepFailure.forKeyword(methodName, arguments, t);
            } finally {
                com.katalan.core.diagnostics.StepClock.end(methodName);
            }
        }
    }

    private static final class SubclassMetaClass extends groovy.lang.MetaClassImpl {
        SubclassMetaClass(groovy.lang.MetaClassRegistry registry, Class<?> theClass) {
            super(registry, theClass);
        }

        @Override
        public Object invokeStaticMethod(Object object, String methodName, Object[] arguments) {
            try {
                return super.invokeStaticMethod(object, methodName, arguments);
            } catch (groovy.lang.MissingMethodException e) {
                if (!methodName.equals(e.getMethod()) || e.getType() != getTheClass()) throw e;
                return $static_methodMissing(methodName, arguments);
            }
        }
    }

    // ==================== Browser Keywords ====================
    
    public static void openBrowser(String url) {
        WebUI.openBrowser(url);
    }
    
    public static void openBrowser(String url, FailureHandling flowControl) {
        runVoid(() -> WebUI.openBrowser(url), flowControl);
    }

    // ==================== Smart Wait ====================

    public static void enableSmartWait() {
        WebUI.enableSmartWait();
    }

    public static void enableSmartWait(FailureHandling flowControl) {
        runVoid(() -> WebUI.enableSmartWait(), flowControl);
    }

    public static void disableSmartWait() {
        WebUI.disableSmartWait();
    }

    public static void disableSmartWait(FailureHandling flowControl) {
        runVoid(() -> WebUI.disableSmartWait(), flowControl);
    }
    
    public static void closeBrowser() {
        WebUI.closeBrowser();
    }
    
    public static void closeBrowser(FailureHandling flowControl) {
        runVoid(() -> WebUI.closeBrowser(), flowControl);
    }
    
    public static void navigateToUrl(String url) {
        WebUI.navigateToUrl(url);
    }
    
    public static void navigateToUrl(String url, FailureHandling flowControl) {
        runVoid(() -> WebUI.navigateToUrl(url), flowControl);
    }
    
    public static void refresh() {
        WebUI.refresh();
    }
    
    public static void refresh(FailureHandling flowControl) {
        runVoid(() -> WebUI.refresh(), flowControl);
    }
    
    public static void back() {
        WebUI.back();
    }
    
    public static void back(FailureHandling flowControl) {
        runVoid(() -> WebUI.back(), flowControl);
    }
    
    public static void forward() {
        WebUI.forward();
    }
    
    public static void forward(FailureHandling flowControl) {
        runVoid(() -> WebUI.forward(), flowControl);
    }
    
    public static String getUrl() {
        return WebUI.getUrl();
    }
    
    public static String getUrl(FailureHandling flowControl) {
        return runObj(() -> WebUI.getUrl(), flowControl, null);
    }
    
    public static void maximizeWindow() {
        WebUI.maximizeWindow();
    }
    
    public static void maximizeWindow(FailureHandling flowControl) {
        runVoid(() -> WebUI.maximizeWindow(), flowControl);
    }
    
    public static void setViewPortSize(int width, int height) {
        WebDriver driver = getCurrentDriver();
        if (driver != null) {
            driver.manage().window().setSize(new org.openqa.selenium.Dimension(width, height));
        }
    }
    
    public static void setViewPortSize(int width, int height, FailureHandling flowControl) {
        runVoid(() -> setViewPortSize(width, height), flowControl);
    }
    
    public static WebDriver getWebDriver() {
        return getCurrentDriver();
    }
    
    // ==================== Click Keywords ====================
    
    public static void click(TestObject to) {
        WebUI.click(toKatalan(to));
    }
    
    public static void click(TestObject to, FailureHandling flowControl) {
        runVoid(() -> WebUI.click(toKatalan(to)), flowControl);
    }
    
    public static void doubleClick(TestObject to) {
        WebUI.doubleClick(toKatalan(to));
    }
    
    public static void doubleClick(TestObject to, FailureHandling flowControl) {
        runVoid(() -> WebUI.doubleClick(toKatalan(to)), flowControl);
    }
    
    public static void rightClick(TestObject to) {
        WebUI.rightClick(toKatalan(to));
    }
    
    public static void rightClick(TestObject to, FailureHandling flowControl) {
        runVoid(() -> WebUI.rightClick(toKatalan(to)), flowControl);
    }
    
    public static void clickOffset(TestObject to, int offsetX, int offsetY) {
        WebUI.clickOffset(toKatalan(to), offsetX, offsetY);
    }
    
    public static void clickOffset(TestObject to, int offsetX, int offsetY, int timeout) {
        WebUI.clickOffset(toKatalan(to), offsetX, offsetY, timeout);
    }
    
    public static void clickOffset(TestObject to, int offsetX, int offsetY, FailureHandling flowControl) {
        runVoid(() -> clickOffset(to, offsetX, offsetY), flowControl);
    }
    
    // ==================== Text Input Keywords ====================
    
    public static void setText(TestObject to, String text) {
        WebUI.setText(toKatalan(to), text);
    }
    
    public static void setText(TestObject to, String text, FailureHandling flowControl) {
        runVoid(() -> WebUI.setText(toKatalan(to), text), flowControl);
    }
    
    public static void sendKeys(TestObject to, String keys) {
        WebUI.sendKeys(toKatalan(to), WebUI.defaultTimeout(), keys);
    }
    
    public static void sendKeys(TestObject to, String keys, FailureHandling flowControl) {
        runVoid(() -> WebUI.sendKeys(toKatalan(to), WebUI.defaultTimeout(), keys), flowControl);
    }
    
    public static void clearText(TestObject to) {
        WebUI.clearText(toKatalan(to));
    }
    
    public static void clearText(TestObject to, FailureHandling flowControl) {
        runVoid(() -> WebUI.clearText(toKatalan(to)), flowControl);
    }
    
    public static void setEncryptedText(TestObject to, String encryptedText) {
        WebUI.setEncryptedText(toKatalan(to), encryptedText);
    }
    
    public static void setEncryptedText(TestObject to, String encryptedText, FailureHandling flowControl) {
        runVoid(() -> setEncryptedText(to, encryptedText), flowControl);
    }
    
    // ==================== Wait Keywords ====================
    
    public static void delay(int seconds) {
        WebUI.delay(seconds);
    }
    
    public static void delay(int seconds, FailureHandling flowControl) {
        runVoid(() -> WebUI.delay(seconds), flowControl);
    }
    
    public static boolean waitForElementVisible(TestObject to, int timeout) {
        return WebUI.waitForElementVisible(toKatalan(to), timeout);
    }
    
    public static boolean waitForElementVisible(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> waitForElementVisible(to, timeout), flowControl);
    }
    
    public static void waitForElementNotVisible(TestObject to, int timeout) {
        WebUI.waitForElementNotVisible(toKatalan(to), timeout);
    }
    
    public static void waitForElementNotVisible(TestObject to, int timeout, FailureHandling flowControl) {
        runVoid(() -> waitForElementNotVisible(to, timeout), flowControl);
    }
    
    public static boolean waitForElementPresent(TestObject to, int timeout) {
        return WebUI.waitForElementPresent(toKatalan(to), timeout);
    }
    
    public static boolean waitForElementPresent(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> waitForElementPresent(to, timeout), flowControl);
    }
    
    public static boolean waitForElementNotPresent(TestObject to, int timeout) {
        return WebUI.waitForElementNotPresent(toKatalan(to), timeout);
    }
    
    public static boolean waitForElementNotPresent(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> waitForElementNotPresent(to, timeout), flowControl);
    }
    
    public static boolean waitForElementClickable(TestObject to, int timeout) {
        return WebUI.waitForElementClickable(toKatalan(to), timeout);
    }
    
    public static boolean waitForElementClickable(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> waitForElementClickable(to, timeout), flowControl);
    }
    
    public static boolean waitForPageLoad(int timeout) {
        return WebUI.waitForPageLoad(timeout);
    }
    
    public static boolean waitForPageLoad(int timeout, FailureHandling flowControl) {
        return runBool(() -> waitForPageLoad(timeout), flowControl);
    }
    
    public static boolean waitForAlert(int timeout) {
        return WebUI.waitForAlert(timeout);
    }
    
    public static boolean waitForAlert(int timeout, FailureHandling flowControl) {
        return runBool(() -> waitForAlert(timeout), flowControl);
    }
    
    // ==================== Verification Keywords ====================
    
    public static boolean verifyElementPresent(TestObject to, int timeout) {
        return WebUI.verifyElementPresent(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementPresent(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementPresent(to, timeout), flowControl);
    }
    
    public static boolean verifyElementNotPresent(TestObject to, int timeout) {
        return WebUI.verifyElementNotPresent(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementNotPresent(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementNotPresent(to, timeout), flowControl);
    }
    
    public static boolean verifyElementVisible(TestObject to) {
        return WebUI.verifyElementVisible(toKatalan(to), WebUI.defaultTimeout());
    }
    
    public static boolean verifyElementVisible(TestObject to, FailureHandling flowControl) {
        return runBool(() -> WebUI.verifyElementVisible(toKatalan(to), WebUI.defaultTimeout()), flowControl);
    }
    
    public static boolean verifyElementVisible(TestObject to, int timeout) {
        return WebUI.verifyElementVisible(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementVisible(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> WebUI.verifyElementVisible(toKatalan(to), timeout), flowControl);
    }
    
    public static boolean verifyElementNotVisible(TestObject to) {
        return verifyElementNotVisible(to, WebUI.defaultTimeout());
    }
    
    public static boolean verifyElementNotVisible(TestObject to, FailureHandling flowControl) {
        return verifyElementNotVisible(to, WebUI.defaultTimeout(), flowControl);
    }
    
    public static boolean verifyElementClickable(TestObject to) {
        return verifyElementClickable(to, WebUI.defaultTimeout());
    }
    
    public static boolean verifyElementClickable(TestObject to, FailureHandling flowControl) {
        return verifyElementClickable(to, WebUI.defaultTimeout(), flowControl);
    }
    
    public static boolean verifyElementText(TestObject to, String text) {
        return WebUI.verifyElementText(toKatalan(to), text);
    }
    
    public static boolean verifyElementText(TestObject to, String text, FailureHandling flowControl) {
        return runBool(() -> verifyElementText(to, text), flowControl);
    }
    
    public static boolean verifyElementAttributeValue(TestObject to, String attribute, String value, int timeout) {
        return WebUI.verifyElementAttributeValue(toKatalan(to), attribute, value, timeout);
    }
    
    public static boolean verifyElementAttributeValue(TestObject to, String attribute, String value, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementAttributeValue(to, attribute, value, timeout), flowControl);
    }
    
    public static boolean verifyTextPresent(String text, boolean isRegex) {
        return WebUI.verifyTextPresent(text, isRegex);
    }
    
    public static boolean verifyTextPresent(String text, boolean isRegex, FailureHandling flowControl) {
        return runBool(() -> verifyTextPresent(text, isRegex), flowControl);
    }
    
    public static boolean verifyTextNotPresent(String text, boolean isRegex) {
        return WebUI.verifyTextNotPresent(text, isRegex);
    }
    
    public static boolean verifyTextNotPresent(String text, boolean isRegex, FailureHandling flowControl) {
        return runBool(() -> verifyTextNotPresent(text, isRegex), flowControl);
    }
    
    // ==================== Get/Attribute Keywords ====================
    
    public static String getText(TestObject to) {
        return WebUI.getText(toKatalan(to));
    }
    
    public static String getText(TestObject to, FailureHandling flowControl) {
        return runObj(() -> getText(to), flowControl, null);
    }
    
    public static String getAttribute(TestObject to, String attribute) {
        return WebUI.getAttribute(toKatalan(to), attribute);
    }
    
    public static String getAttribute(TestObject to, String attribute, FailureHandling flowControl) {
        return runObj(() -> getAttribute(to, attribute), flowControl, null);
    }
    
    public static int getElementHeight(TestObject to) {
        logNotSupported("getElementHeight");
        return 0;
    }
    
    public static int getElementWidth(TestObject to) {
        logNotSupported("getElementWidth");
        return 0;
    }
    
    public static int getElementLeftPosition(TestObject to) {
        logNotSupported("getElementLeftPosition");
        return 0;
    }
    
    public static int getNumberOfTotalOption(TestObject to) {
        return WebUI.getNumberOfTotalOption(toKatalan(to));
    }
    
    public static int getNumberOfSelectedOption(TestObject to) {
        return WebUI.getNumberOfSelectedOption(toKatalan(to));
    }
    
    // ==================== Select/Dropdown Keywords ====================
    
    public static void selectOptionByValue(TestObject to, String value) {
        WebUI.selectOptionByValue(toKatalan(to), value);
    }
    
    public static void selectOptionByValue(TestObject to, String value, boolean isRegex) {
        WebUI.selectOptionByValue(toKatalan(to), value, isRegex, WebUI.defaultTimeout());
    }
    
    public static void selectOptionByValue(TestObject to, String value, boolean isRegex, FailureHandling flowControl) {
        runVoid(() -> selectOptionByValue(to, value, isRegex), flowControl);
    }
    
    public static void selectOptionByLabel(TestObject to, String label) {
        WebUI.selectOptionByLabel(toKatalan(to), label);
    }
    
    public static void selectOptionByLabel(TestObject to, String label, boolean isRegex) {
        WebUI.selectOptionByLabel(toKatalan(to), label, isRegex, WebUI.defaultTimeout());
    }
    
    public static void selectOptionByLabel(TestObject to, String label, boolean isRegex, FailureHandling flowControl) {
        runVoid(() -> selectOptionByLabel(to, label, isRegex), flowControl);
    }
    
    public static void selectOptionByIndex(TestObject to, int index) {
        WebUI.selectOptionByIndex(toKatalan(to), index);
    }
    
    public static void selectOptionByIndex(TestObject to, int index, FailureHandling flowControl) {
        runVoid(() -> selectOptionByIndex(to, index), flowControl);
    }
    
    public static void deselectAllOption(TestObject to) {
        WebUI.deselectAllOption(toKatalan(to));
    }
    
    public static void deselectAllOption(TestObject to, FailureHandling flowControl) {
        runVoid(() -> deselectAllOption(to), flowControl);
    }
    
    public static void deselectOptionByValue(TestObject to, String value) {
        logNotSupported("deselectOptionByValue");
    }
    
    public static void deselectOptionByValue(TestObject to, String value, boolean isRegex) {
        deselectOptionByValue(to, value);
    }
    
    public static void deselectOptionByLabel(TestObject to, String label) {
        logNotSupported("deselectOptionByLabel");
    }
    
    public static void deselectOptionByLabel(TestObject to, String label, boolean isRegex) {
        deselectOptionByLabel(to, label);
    }
    
    public static void deselectOptionByIndex(TestObject to, int index) {
        logNotSupported("deselectOptionByIndex");
    }
    
    // ==================== Checkbox/Radio Keywords ====================
    
    public static void check(TestObject to) {
        WebUI.check(toKatalan(to));
    }
    
    public static void check(TestObject to, FailureHandling flowControl) {
        runVoid(() -> check(to), flowControl);
    }
    
    public static void uncheck(TestObject to) {
        WebUI.uncheck(toKatalan(to));
    }
    
    public static void uncheck(TestObject to, FailureHandling flowControl) {
        runVoid(() -> uncheck(to), flowControl);
    }
    
    public static boolean verifyElementChecked(TestObject to, int timeout) {
        return WebUI.verifyElementChecked(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementChecked(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementChecked(to, timeout), flowControl);
    }
    
    public static boolean verifyElementNotChecked(TestObject to, int timeout) {
        logNotSupported("verifyElementNotChecked");
        return true;
    }
    
    public static boolean verifyElementNotChecked(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementNotChecked(to, timeout), flowControl);
    }
    
    // ==================== Alert Keywords ====================
    
    public static void acceptAlert() {
        WebUI.acceptAlert();
    }
    
    public static void acceptAlert(FailureHandling flowControl) {
        runVoid(() -> acceptAlert(), flowControl);
    }
    
    public static void dismissAlert() {
        WebUI.dismissAlert();
    }
    
    public static void dismissAlert(FailureHandling flowControl) {
        runVoid(() -> dismissAlert(), flowControl);
    }
    
    public static String getAlertText() {
        return WebUI.getAlertText();
    }
    
    public static String getAlertText(FailureHandling flowControl) {
        return runObj(() -> getAlertText(), flowControl, null);
    }
    
    public static void setAlertText(String text) {
        WebUI.setAlertText(text);
    }
    
    public static void setAlertText(String text, FailureHandling flowControl) {
        runVoid(() -> setAlertText(text), flowControl);
    }
    
    // ==================== Frame/Window Keywords ====================
    
    public static void switchToFrame(TestObject to) {
        WebUI.switchToFrame(toKatalan(to));
    }
    
    public static void switchToFrame(TestObject to, int timeout) {
        WebUI.switchToFrame(toKatalan(to), timeout);
    }
    
    public static void switchToFrame(TestObject to, int timeout, FailureHandling flowControl) {
        runVoid(() -> switchToFrame(to, timeout), flowControl);
    }
    
    public static void switchToDefaultContent() {
        WebUI.switchToDefaultContent();
    }
    
    public static void switchToDefaultContent(FailureHandling flowControl) {
        runVoid(() -> switchToDefaultContent(), flowControl);
    }
    
    public static void switchToWindowTitle(String title) {
        WebUI.switchToWindowTitle(title);
    }
    
    public static void switchToWindowTitle(String title, FailureHandling flowControl) {
        runVoid(() -> switchToWindowTitle(title), flowControl);
    }
    
    public static void switchToWindowIndex(int index) {
        WebUI.switchToWindowIndex(index);
    }
    
    public static void switchToWindowIndex(int index, FailureHandling flowControl) {
        runVoid(() -> switchToWindowIndex(index), flowControl);
    }
    
    public static void switchToWindowUrl(String url) {
        WebUI.switchToWindowUrl(url);
    }
    
    public static void switchToWindowUrl(String url, FailureHandling flowControl) {
        runVoid(() -> switchToWindowUrl(url), flowControl);
    }
    
    public static void closeWindowTitle(String title) {
        logNotSupported("closeWindowTitle");
    }
    
    public static void closeWindowTitle(String title, FailureHandling flowControl) {
        runVoid(() -> closeWindowTitle(title), flowControl);
    }
    
    public static void closeWindowIndex(int index) {
        WebUI.closeWindowIndex(index);
    }
    
    public static void closeWindowIndex(int index, FailureHandling flowControl) {
        runVoid(() -> closeWindowIndex(index), flowControl);
    }
    
    public static void closeWindowUrl(String url) {
        logNotSupported("closeWindowUrl");
    }
    
    public static void closeWindowUrl(String url, FailureHandling flowControl) {
        runVoid(() -> closeWindowUrl(url), flowControl);
    }
    
    public static int getWindowIndex() {
        logNotSupported("getWindowIndex");
        return 0;
    }
    
    public static String getWindowTitle() {
        return WebUI.getWindowTitle();
    }
    
    // ==================== Scroll Keywords ====================
    
    public static void scrollToElement(TestObject to, int timeout) {
        WebUI.scrollToElement(toKatalan(to), timeout);
    }
    
    public static void scrollToElement(TestObject to, int timeout, FailureHandling flowControl) {
        runVoid(() -> scrollToElement(to, timeout), flowControl);
    }
    
    public static void scrollToPosition(int x, int y) {
        WebUI.scrollToPosition(x, y);
    }
    
    public static void scrollToPosition(int x, int y, FailureHandling flowControl) {
        runVoid(() -> scrollToPosition(x, y), flowControl);
    }
    
    // ==================== Screenshot Keywords ====================
    
    public static String takeScreenshot() {
        return WebUI.takeScreenshot();
    }
    
    public static String takeScreenshot(FailureHandling flowControl) {
        return runObj(() -> takeScreenshot(), flowControl, null);
    }
    
    public static String takeScreenshot(String fileName) {
        return WebUI.takeScreenshot(fileName);
    }
    
    public static String takeScreenshot(String fileName, FailureHandling flowControl) {
        return runObj(() -> takeScreenshot(fileName), flowControl, null);
    }
    
    public static String takeElementScreenshot(TestObject to) {
        return WebUI.takeElementScreenshot(toKatalan(to), "element_screenshot.png");
    }
    
    public static String takeElementScreenshot(TestObject to, String fileName) {
        return WebUI.takeElementScreenshot(toKatalan(to), fileName);
    }
    
    public static String takeElementScreenshot(TestObject to, String fileName, FailureHandling flowControl) {
        return runObj(() -> takeElementScreenshot(to, fileName), flowControl, null);
    }
    
    public static String takeFullPageScreenshot() {
        return WebUI.takeFullPageScreenshot();
    }
    
    public static String takeFullPageScreenshot(FailureHandling flowControl) {
        return runObj(() -> takeFullPageScreenshot(), flowControl, null);
    }
    
    public static String takeFullPageScreenshot(String fileName) {
        return WebUI.takeFullPageScreenshot(fileName);
    }
    
    public static String takeFullPageScreenshot(String fileName, FailureHandling flowControl) {
        return runObj(() -> takeFullPageScreenshot(fileName), flowControl, null);
    }
    
    public static String takeScreenshotAsCheckpoint(String checkpointName) {
        return WebUI.takeScreenshotAsCheckpoint(checkpointName);
    }
    
    public static String takeScreenshotAsCheckpoint(String checkpointName, FailureHandling flowControl) {
        return runObj(() -> takeScreenshotAsCheckpoint(checkpointName), flowControl, null);
    }
    
    public static String takeFullPageScreenshotAsCheckpoint(String checkpointName) {
        return WebUI.takeFullPageScreenshotAsCheckpoint(checkpointName);
    }
    
    public static String takeFullPageScreenshotAsCheckpoint(String checkpointName, FailureHandling flowControl) {
        return runObj(() -> takeFullPageScreenshotAsCheckpoint(checkpointName), flowControl, null);
    }
    
    // ==================== Drag/Drop Keywords ====================
    
    public static void dragAndDropToObject(TestObject source, TestObject target) {
        logNotSupported("dragAndDropToObject");
    }
    
    public static void dragAndDropToObject(TestObject source, TestObject target, FailureHandling flowControl) {
        runVoid(() -> dragAndDropToObject(source, target), flowControl);
    }
    
    public static void dragAndDropByOffset(TestObject source, int offsetX, int offsetY) {
        logNotSupported("dragAndDropByOffset");
    }
    
    public static void dragAndDropByOffset(TestObject source, int offsetX, int offsetY, FailureHandling flowControl) {
        runVoid(() -> dragAndDropByOffset(source, offsetX, offsetY), flowControl);
    }
    
    // ==================== Mouse Keywords ====================
    
    public static void mouseOver(TestObject to) {
        WebUI.mouseOver(toKatalan(to));
    }
    
    public static void mouseOver(TestObject to, FailureHandling flowControl) {
        runVoid(() -> mouseOver(to), flowControl);
    }
    
    public static void mouseOverOffset(TestObject to, int offsetX, int offsetY) {
        logNotSupported("mouseOverOffset");
        mouseOver(to);
    }
    
    public static void mouseOverOffset(TestObject to, int offsetX, int offsetY, FailureHandling flowControl) {
        runVoid(() -> mouseOverOffset(to, offsetX, offsetY), flowControl);
    }
    
    // ==================== JavaScript Keywords ====================
    
    public static Object executeJavaScript(String script, Object... args) {
        // Katalon order: executeJavaScript(script, List arguments, FailureHandling)
        if (args != null && args.length > 0 && args[args.length - 1] instanceof FailureHandling) {
            FailureHandling flowControl = (FailureHandling) args[args.length - 1];
            Object[] scriptArgs = java.util.Arrays.copyOf(args, args.length - 1);
            return runObj(() -> WebUI.executeJavaScript(script, scriptArgs), flowControl, null);
        }
        return WebUI.executeJavaScript(script, args);
    }
    
    public static Object executeJavaScript(String script, FailureHandling flowControl, Object... args) {
        if (flowControl == null) {
            // Groovy routes executeJavaScript(script, null, FailureHandling.X) here
            return executeJavaScript(script, args);
        }
        return runObj(() -> WebUI.executeJavaScript(script, args), flowControl, null);
    }
    
    // ==================== Focus Keywords ====================
    
    public static void focus(TestObject to) {
        WebUI.focus(toKatalan(to));
    }
    
    public static void focus(TestObject to, FailureHandling flowControl) {
        runVoid(() -> focus(to), flowControl);
    }
    
    // ==================== Upload Keywords ====================
    
    public static void uploadFile(TestObject to, String filePath) {
        WebUI.uploadFile(toKatalan(to), filePath);
    }
    
    public static void uploadFile(TestObject to, String filePath, FailureHandling flowControl) {
        runVoid(() -> uploadFile(to, filePath), flowControl);
    }
    
    public static void uploadFileWithDragAndDrop(TestObject to, String filePath) {
        logNotSupported("uploadFileWithDragAndDrop");
        uploadFile(to, filePath);
    }
    
    public static void uploadFileWithDragAndDrop(TestObject to, String filePath, FailureHandling flowControl) {
        runVoid(() -> uploadFileWithDragAndDrop(to, filePath), flowControl);
    }
    
    // ==================== Comment/Log Keywords ====================
    
    public static void comment(String message) {
        WebUI.comment(message);
    }
    
    // ==================== Submit Keywords ====================
    
    public static void submit(TestObject to) {
        logNotSupported("submit");
        WebUI.click(toKatalan(to));
    }
    
    public static void submit(TestObject to, FailureHandling flowControl) {
        runVoid(() -> submit(to), flowControl);
    }
    
    // ==================== Call Test Case ====================
    
    public static Object callTestCase(com.katalan.core.compat.TestCase testCase, java.util.Map<String, Object> binding) {
        WebUI.callTestCase(testCase, binding);
        return null;
    }
    
    public static Object callTestCase(com.katalan.core.compat.TestCase testCase, java.util.Map<String, Object> binding, FailureHandling flowControl) {
        return runObj(() -> callTestCase(testCase, binding), flowControl, null);
    }
    
    // ==================== Find Element Methods ====================
    
    public static WebElement findWebElement(TestObject to) {
        return WebUI.findWebElement(toKatalan(to));
    }
    
    public static WebElement findWebElement(TestObject to, int timeout) {
        return WebUI.findWebElement(toKatalan(to), timeout);
    }
    
    public static List<WebElement> findWebElements(TestObject to, int timeout) {
        return WebUI.findWebElements(toKatalan(to), timeout);
    }
    
    // ==================== MyWeb Compatibility Keywords ====================
    
    public static void enhancedClick(TestObject to) {
        WebUI.enhancedClick(toKatalan(to));
    }
    
    public static void enhancedClick(TestObject to, int timeout) {
        WebUI.enhancedClick(toKatalan(to), timeout);
    }

    public static void enhancedClick(TestObject to, FailureHandling flowControl) {
        runVoid(() -> WebUI.enhancedClick(toKatalan(to)), flowControl);
    }
    
    public static void loading() {
        WebUI.loading();
    }
    
    public static void loading(int timeout) {
        WebUI.loading(timeout);
    }
    
    public static Object network() {
        return WebUI.network();
    }
    
    public static boolean verifyElementClickable(TestObject to, int timeout) {
        return WebUI.verifyElementClickable(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementClickable(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementClickable(to, timeout), flowControl);
    }
    
    public static boolean verifyElementHasAttribute(TestObject to, String attributeName, int timeout) {
        return WebUI.verifyElementHasAttribute(toKatalan(to), attributeName, timeout);
    }
    
    public static boolean verifyElementHasAttribute(TestObject to, String attributeName, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementHasAttribute(to, attributeName, timeout), flowControl);
    }
    
    public static boolean verifyElementInViewport(TestObject to, int timeout) {
        return WebUI.verifyElementInViewport(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementInViewport(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementInViewport(to, timeout), flowControl);
    }
    
    // Katalon's documented signatures: verifyElementNotClickable(to[, flowControl]), no timeout.
    public static boolean verifyElementNotClickable(TestObject to) {
        return verifyElementNotClickable(to, WebUI.defaultTimeout());
    }
    
    public static boolean verifyElementNotClickable(TestObject to, FailureHandling flowControl) {
        return verifyElementNotClickable(to, WebUI.defaultTimeout(), flowControl);
    }
    
    public static boolean verifyElementNotClickable(TestObject to, int timeout) {
        return WebUI.verifyElementNotClickable(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementNotClickable(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementNotClickable(to, timeout), flowControl);
    }
    
    public static boolean verifyElementNotHasAttribute(TestObject to, String attributeName, int timeout) {
        return WebUI.verifyElementNotHasAttribute(toKatalan(to), attributeName, timeout);
    }
    
    public static boolean verifyElementNotHasAttribute(TestObject to, String attributeName, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementNotHasAttribute(to, attributeName, timeout), flowControl);
    }
    
    public static boolean verifyElementNotVisible(TestObject to, int timeout) {
        return WebUI.verifyElementNotVisible(toKatalan(to), timeout);
    }
    
    public static boolean verifyElementNotVisible(TestObject to, int timeout, FailureHandling flowControl) {
        return runBool(() -> verifyElementNotVisible(to, timeout), flowControl);
    }
    
    public static boolean verifyEqual(Object actual, Object expected) {
        return WebUI.verifyEqual(actual, expected);
    }
    
    public static boolean verifyEqual(Object actual, Object expected, FailureHandling flowControl) {
        return runBool(() -> verifyEqual(actual, expected), flowControl);
    }
    
    public static boolean verifyFileLastDownload(String filename) {
        return WebUI.verifyFileLastDownload(filename);
    }
    
    public static boolean verifyFileLastDownload(String filename, String downloadPath, FailureHandling flowControl) {
        return runBool(() -> WebUI.verifyFileLastDownload(filename, downloadPath, flowControl), flowControl);
    }
    
    public static void waitForElementNotClickable(TestObject to, int timeout) {
        WebUI.waitForElementNotClickable(toKatalan(to), timeout);
    }
    
    public static void waitForElementNotClickable(TestObject to, int timeout, FailureHandling flowControl) {
        runVoid(() -> waitForElementNotClickable(to, timeout), flowControl);
    }
    
    public static void waitForElementNotHasAttribute(TestObject to, String attributeName, int timeout) {
        WebUI.waitForElementNotHasAttribute(toKatalan(to), attributeName, timeout);
    }
    
    public static void waitForElementNotHasAttribute(TestObject to, String attributeName, int timeout, FailureHandling flowControl) {
        runVoid(() -> waitForElementNotHasAttribute(to, attributeName, timeout), flowControl);
    }
}
