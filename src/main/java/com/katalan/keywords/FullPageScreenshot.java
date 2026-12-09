package com.katalan.keywords;

import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chromium.ChromiumDriver;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Captures the whole scrollable page (not just the viewport) as PNG bytes.
 *
 * <p>Strategy, in order: Chromium DevTools ({@code captureBeyondViewport}), Firefox native
 * full-page screenshot, then scroll-and-stitch for any other driver.
 */
final class FullPageScreenshot {

    private static final Logger logger = LoggerFactory.getLogger(FullPageScreenshot.class);

    private FullPageScreenshot() {
    }

    static byte[] capture(WebDriver driver) throws IOException {
        if (driver instanceof ChromiumDriver) {
            try {
                return captureChromium((ChromiumDriver) driver);
            } catch (RuntimeException e) {
                logger.warn("CDP full page screenshot failed, falling back to stitching: {}", e.getMessage());
            }
        } else if (driver instanceof FirefoxDriver) {
            try {
                return ((FirefoxDriver) driver).getFullPageScreenshotAs(OutputType.BYTES);
            } catch (RuntimeException e) {
                logger.warn("Firefox full page screenshot failed, falling back to stitching: {}", e.getMessage());
            }
        }
        return captureByStitching(driver);
    }

    @SuppressWarnings("unchecked")
    private static byte[] captureChromium(ChromiumDriver driver) {
        Map<String, Object> metrics = driver.executeCdpCommand("Page.getLayoutMetrics", new HashMap<>());
        Map<String, Object> size = (Map<String, Object>) metrics.getOrDefault("cssContentSize",
                metrics.get("contentSize"));
        double width = ((Number) size.get("width")).doubleValue();
        double height = ((Number) size.get("height")).doubleValue();

        Map<String, Object> clip = new HashMap<>();
        clip.put("x", 0);
        clip.put("y", 0);
        clip.put("width", Math.ceil(width));
        clip.put("height", Math.ceil(height));
        clip.put("scale", 1);

        Map<String, Object> params = new HashMap<>();
        params.put("format", "png");
        params.put("captureBeyondViewport", true);
        params.put("fromSurface", true);
        params.put("clip", clip);

        Map<String, Object> result = driver.executeCdpCommand("Page.captureScreenshot", params);
        return Base64.getDecoder().decode((String) result.get("data"));
    }

    /** Scrolls through the page, grabbing one viewport per step, and joins the slices. */
    static byte[] captureByStitching(WebDriver driver) throws IOException {
        JavascriptExecutor js = (JavascriptExecutor) driver;
        TakesScreenshot shooter = (TakesScreenshot) driver;

        Object origX = js.executeScript("return window.pageXOffset || 0;");
        Object origY = js.executeScript("return window.pageYOffset || 0;");
        long totalHeight = toLong(js.executeScript(
                "return Math.max(document.body.scrollHeight, document.documentElement.scrollHeight);"));
        long viewHeight = toLong(js.executeScript("return window.innerHeight;"));
        if (viewHeight <= 0) {
            viewHeight = 1;
        }

        try {
            BufferedImage full = null;
            double scale = 1;
            for (long y = 0; y < totalHeight; y += viewHeight) {
                js.executeScript("window.scrollTo(0, arguments[0]);", y);
                // The browser clamps the last scroll, so read back where we really are.
                long actualY = toLong(js.executeScript("return window.pageYOffset;"));
                BufferedImage slice = ImageIO.read(new ByteArrayInputStream(shooter.getScreenshotAs(OutputType.BYTES)));
                if (full == null) {
                    scale = (double) slice.getHeight() / viewHeight;
                    full = new BufferedImage(slice.getWidth(), (int) Math.round(totalHeight * scale),
                            BufferedImage.TYPE_INT_ARGB);
                }
                Graphics2D g = full.createGraphics();
                try {
                    g.drawImage(slice, 0, (int) Math.round(actualY * scale), null);
                } finally {
                    g.dispose();
                }
            }
            if (full == null) {
                return shooter.getScreenshotAs(OutputType.BYTES);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(full, "png", out);
            return out.toByteArray();
        } finally {
            js.executeScript("window.scrollTo(arguments[0], arguments[1]);", origX, origY);
        }
    }

    private static long toLong(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0;
    }
}
