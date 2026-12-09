package com.katalan.keywords;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FullPageScreenshotTest {

    private static ChromeDriver driver;

    // 3000px tall page: red top 1000, green middle 1000, blue bottom 1000.
    private static final String PAGE = "data:text/html,<html><body style='margin:0'>"
            + "<div style='height:1000px;background:rgb(255,0,0)'></div>"
            + "<div style='height:1000px;background:rgb(0,255,0)'></div>"
            + "<div style='height:1000px;background:rgb(0,0,255)'></div></body></html>";

    @BeforeAll
    static void start() {
        try {
            ChromeOptions o = new ChromeOptions();
            o.addArguments("--headless=new", "--window-size=800,600", "--force-device-scale-factor=1");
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

    private static BufferedImage img(byte[] png) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    private static int rgb(BufferedImage i, int y) {
        return i.getRGB(10, y) & 0xFFFFFF;
    }

    private static void assertThreeBands(BufferedImage i) {
        assertEquals(3000, i.getHeight(), "height must cover whole page");
        assertEquals(0xFF0000, rgb(i, 500));
        assertEquals(0x00FF00, rgb(i, 1500));
        assertEquals(0x0000FF, rgb(i, 2500));
        assertEquals(0x0000FF, rgb(i, 2999));
    }

    @Test
    void viewportShotIsShorterThanPage() throws Exception {
        BufferedImage v = img(((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
        assertTrue(v.getHeight() < 3000);
    }

    @Test
    void chromiumCdpCapturesWholePage() throws Exception {
        assertThreeBands(img(FullPageScreenshot.capture(driver)));
    }

    @Test
    void stitchingCapturesWholePage() throws Exception {
        assertThreeBands(img(FullPageScreenshot.captureByStitching(driver)));
    }

    @Test
    void webUiKeywordSavesTimestampNamedFullPagePng(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        com.katalan.core.context.ExecutionContext ctx = new com.katalan.core.context.ExecutionContext(
                com.katalan.core.config.RunConfiguration.builder().screenshotPath(dir).build());
        ctx.setWebDriver(driver);
        com.katalan.core.context.ExecutionContext.setCurrent(ctx);
        try {
            String path = WebUI.takeFullPageScreenshot();
            java.nio.file.Path p = java.nio.file.Path.of(path);
            assertEquals(dir, p.getParent());
            assertTrue(p.getFileName().toString().matches("\\d+\\.png"), p.getFileName().toString());
            assertThreeBands(ImageIO.read(p.toFile()));

            String named = WebUI.takeFullPageScreenshot("custom");
            assertEquals("custom.png", java.nio.file.Path.of(named).getFileName().toString());
        } finally {
            com.katalan.core.context.ExecutionContext.clearCurrent();
        }
    }

    @Test
    void stitchingRestoresScrollPosition() throws Exception {
        driver.executeScript("window.scrollTo(0, 700);");
        FullPageScreenshot.captureByStitching(driver);
        assertEquals(700L, ((Number) driver.executeScript("return window.pageYOffset;")).longValue());
        driver.executeScript("window.scrollTo(0, 0);");
    }
}
