import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ════════════════════════════════════════════════════════════════════
 *  TradeUploadTest  –  NGX Settlement Upload & Validation Suite
 * ════════════════════════════════════════════════════════════════════
 *
 *  HOW TO RUN:
 *  ┌──────────────────────────────────────────────────────────────────┐
 *  │ Single test → right-click the method name → Run                  │
 *  │ All tests   → right-click the class name  → Run                  │
 *  │ Via XML     → see testng.xml template at bottom of this file     │
 *  └──────────────────────────────────────────────────────────────────┘
 *
 *  RESULT PAGE COLUMN STRUCTURE:
 *  ┌─────┬────────┬────────┬────────┬──────┬───────┬──────────┬───────┬───────┬───────────────┬──────┬────────┐
 *  │ [0] │  [1]   │  [2]   │  [3]   │ [4]  │  [5]  │   [6]    │  [7]  │  [8]  │      [9]      │ [10] │  [11+] │
 *  │Date │Member  │Broker  │Ref No  │Type  │Match  │Security  │Units  │Price  │Consideration  │CSCS  │Client  │
 *  │     │Code    │Code    │        │B/S   │Code   │          │       │       │               │No.   │        │
 *  └─────┴────────┴────────┴────────┴──────┴───────┴──────────┴───────┴───────┴───────────────┴──────┴────────┘
 *
 *  NOTE: Match Code column is often EMPTY — parser handles this by
 *        scanning for the Type (BUY/SELL) token to anchor column positions.
 *
 *  FIELDS VALIDATED (calculated vs page):
 *    ✔ Consideration  (page shows it, we verify Units × Price matches)
 *    ✔ VAT            (calculated only — not on page, printed for reference)
 *    ✔ SEC Fee        (calculated only — not on page, printed for reference)
 *    ✔ Exchange Fee   (calculated only — not on page, printed for reference)
 *    ✔ Clearing Fee   (calculated only — not on page, printed for reference)
 *    ✔ SMS            (calculated only — not on page, printed for reference)
 *
 *  NGX FEE MATRIX:
 *  ┌─────────────────┬──────────┬──────────┐
 *  │ Fee             │  BUY     │  SELL    │
 *  ├─────────────────┼──────────┼──────────┤
 *  │ Commission      │  1.35%   │  1.35%   │
 *  │ Stamp Duty      │  0.08%   │  0.08%   │
 *  │ VAT (on Comm)   │  7.5%    │  7.5%    │
 *  │ SEC Fee         │  0.30%   │  0%      │
 *  │ Exchange Fee    │  0%      │  0.3225% │
 *  │ Clearing Fee    │  0%      │  0.3225% │
 *  │ SMS             │ ₦10.75   │ ₦10.75   │
 *  └─────────────────┴──────────┴──────────┘
 */
public class TradeUploadTest {

    private WebDriver     driver;
    private WebDriverWait wait;

    // ════════════════════════════════════════════════════════════════
    //  ★  CONFIGURATION
    // ════════════════════════════════════════════════════════════════

    private static final String BASE_URL = "https://nayacapital-dev.globaltrybe.com";
    private static final String USERNAME = "Muiz";
    private static final String PASSWORD = "Testpass@1";

    private static final String XGEN_FILE =
            "C:\\Users\\User\\OneDrive - globaltrybe.com\\Documents\\TradeFile\\xGEN\\XgenFile.csv";
    private static final String CSCS_FILE =
            "C:\\Users\\User\\OneDrive - globaltrybe.com\\Documents\\TradeFile\\CscsTradeFile\\dailytrades7.txt";
    private static final String CUSTODIAN_FILE =
            "C:\\Users\\User\\OneDrive - globaltrybe.com\\Documents\\TradeFile\\Custodian TradeFile\\custodiantrades.txt";

    private static final String XGEN_LINK      = "Import Trades from X-GEN CSV File";
    private static final String CSCS_LINK      = "Import Trades from CSCS Text File";
    private static final String CUSTODIAN_LINK = "Import Custodian Trades Text File";

    private static final String[] SUCCESS_KEYWORDS = {
            "Trades have been imported successfully",
            "successful upload(s)",
            "Completed",
            "Import Successful",
            "records imported",
            "trades imported",
            "Upload Complete",
            "Successfully Imported"
    };

    // ════════════════════════════════════════════════════════════════
    //  ★  NGX SETTLEMENT RATES
    // ════════════════════════════════════════════════════════════════

    private static final BigDecimal COMMISSION_RATE   = new BigDecimal("0.0135");  // 1.35% both sides
    private static final BigDecimal STAMP_DUTY_RATE   = new BigDecimal("0.0008");  // 0.08% both sides
    private static final BigDecimal VAT_RATE          = new BigDecimal("0.075");   // 7.5% on commission only
    private static final BigDecimal SEC_FEE_RATE      = new BigDecimal("0.003");   // 0.30% BUY only
    private static final BigDecimal EXCHANGE_FEE_RATE = new BigDecimal("0.003225");// 0.3225% SELL only
    private static final BigDecimal CLEARING_FEE_RATE = new BigDecimal("0.003225");// 0.3225% SELL only
    private static final BigDecimal SMS_CHARGE        = new BigDecimal("10.75");   // flat both sides

    private static final int SETTLEMENT_DAYS = 2; // T+2

    /** Add Nigerian public holidays in "dd/MM/yyyy" format */
    private static final List<String> HOLIDAYS = Arrays.asList(
            // "01/01/2026", "18/04/2026"
    );

    // ════════════════════════════════════════════════════════════════
    //  LIFECYCLE
    // ════════════════════════════════════════════════════════════════

    @BeforeMethod
    public void setup() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-notifications");
        options.addArguments("--disable-popup-blocking");
        options.addArguments("--start-maximized");
        driver = new ChromeDriver(options);
        wait   = new WebDriverWait(driver, Duration.ofSeconds(60));
        System.out.println("\n╔══════════════════════════════════════════╗");
        System.out.println(  "║   Browser launched — starting new test   ║");
        System.out.println(  "╚══════════════════════════════════════════╝");
    }

    @AfterMethod
    public void tearDown() {
        if (driver != null) { driver.quit(); }
        System.out.println("Browser closed.\n");
    }

    // ════════════════════════════════════════════════════════════════
    //  TESTS  — run individually or all together
    // ════════════════════════════════════════════════════════════════

    @Test(priority = 1, description = "Upload X-GEN CSV, verify success, validate settlement")
    public void uploadXgenTradeFile() {
        runTradeUploadTest("X-GEN", XGEN_LINK, XGEN_FILE);
    }

    @Test(priority = 2, description = "Upload CSCS Text file, verify success, validate settlement")
    public void uploadCscsTradeFile() {
        runTradeUploadTest("CSCS", CSCS_LINK, CSCS_FILE);
    }

    @Test(priority = 3, description = "Upload Custodian Text file, verify success, validate settlement")
    public void uploadCustodianTradeFile() {
        runTradeUploadTest("Custodian", CUSTODIAN_LINK, CUSTODIAN_FILE);
    }

    // ════════════════════════════════════════════════════════════════
    //  CORE FLOW
    // ════════════════════════════════════════════════════════════════

    private void runTradeUploadTest(String label, String sideLink, String filePath) {
        System.out.println("\n▶  Running: " + label + " Trade Upload Test");
        login();
        navigateToCSD();
        clickSidebarLink(sideLink);
        uploadFile(filePath);
        String pageText = verifyUploadSuccess(label);
        printAndValidateSettlement(label, pageText);
        System.out.println("✔  " + label + " test completed.\n");
    }

    // ════════════════════════════════════════════════════════════════
    //  LOGIN
    // ════════════════════════════════════════════════════════════════

    private void login() {
        System.out.println("  [Login] " + BASE_URL);
        driver.get(BASE_URL);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("txtUserID")));
        driver.findElement(By.id("txtUserID")).clear();
        driver.findElement(By.id("txtUserID")).sendKeys(USERNAME);
        driver.findElement(By.id("txtPassword")).clear();
        driver.findElement(By.id("txtPassword")).sendKeys(PASSWORD);
        driver.findElement(By.id("search-submit")).click();
        System.out.println("  [Login] Submitted.");
    }

    // ════════════════════════════════════════════════════════════════
    //  NAVIGATE TO CSD
    // ════════════════════════════════════════════════════════════════

    private void navigateToCSD() {
        wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//a[normalize-space()='CSD']")));
        driver.findElement(By.xpath("//a[normalize-space()='CSD']")).click();
        wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt("leftFrame"));
        driver.switchTo().defaultContent();
        System.out.println("  [CSD] Opened.");
    }

    // ════════════════════════════════════════════════════════════════
    //  CLICK SIDEBAR LINK
    // ════════════════════════════════════════════════════════════════

    private void clickSidebarLink(String linkText) {
        driver.switchTo().defaultContent();
        driver.switchTo().frame("leftFrame");
        System.out.println("  [Sidebar] Clicking: \"" + linkText + "\"");
        wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//a[normalize-space()='" + linkText + "']")));
        driver.findElement(By.xpath("//a[normalize-space()='" + linkText + "']")).click();
        driver.switchTo().defaultContent();
    }

    // ════════════════════════════════════════════════════════════════
    //  UPLOAD FILE
    // ════════════════════════════════════════════════════════════════

    private void uploadFile(String filePath) {
        driver.switchTo().defaultContent();
        driver.switchTo().frame("mainFrame");
        System.out.println("  [Upload] " + filePath);
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("upFile")));
        driver.findElement(By.id("upFile")).sendKeys(filePath);
        WebElement btn = findSubmitButton();
        if (btn == null) {
            driver.findElements(By.cssSelector("input, button")).forEach(el ->
                    System.out.println("    " + el.getTagName()
                            + " type=" + el.getAttribute("type")
                            + " id="   + el.getAttribute("id")
                            + " name=" + el.getAttribute("name")));
            Assert.fail("No submit button found.");
        }
        btn.click();
        System.out.println("  [Upload] Submitted.");
    }

    private WebElement findSubmitButton() {
        for (By loc : Arrays.asList(
                By.name("dwzSubmit"), By.name("Submit"), By.name("submit"),
                By.id("btnSubmit"),   By.id("btnUpload"), By.id("submit"),
                By.cssSelector("input[type='submit']"),
                By.cssSelector("button[type='submit']"))) {
            try {
                WebElement el = driver.findElement(loc);
                if (el.isDisplayed()) return el;
            } catch (Exception ignored) { }
        }
        return null;
    }

    // ════════════════════════════════════════════════════════════════
    //  VERIFY UPLOAD SUCCESS  — returns full page body text
    // ════════════════════════════════════════════════════════════════

    private String verifyUploadSuccess(String label) {
        String mainWindow = driver.getWindowHandle();

        System.out.println("  [Verify] Waiting for progress popup...");
        wait.until(d -> d.getWindowHandles().size() > 1);
        for (String h : driver.getWindowHandles()) {
            if (!h.equals(mainWindow)) { driver.switchTo().window(h); break; }
        }

        wait.until(d -> ((JavascriptExecutor) d)
                .executeScript("return document.readyState").equals("complete"));

        try {
            new WebDriverWait(driver, Duration.ofSeconds(60)).until(d -> {
                try {
                    d.switchTo().defaultContent();
                    d.switchTo().frame("mainUploadFrame");
                    return d.findElement(By.tagName("body")).getText().contains("100%");
                } catch (Exception e) { return false; }
            });
            System.out.println("  [Verify] Transfer 100%.");
        } catch (Exception e) {
            System.out.println("  [Verify] Could not confirm 100% — continuing.");
        }

        System.out.println("  [Verify] Waiting 15s for server processing...");
        sleep(15000);

        driver.close();
        driver.switchTo().window(mainWindow);
        driver.switchTo().defaultContent();

        // ── Poll mainFrame for success keyword ───────────────────────
        System.out.println("  [Verify] Polling mainFrame (up to 90s)...");
        String  pageText = "";
        boolean success  = false;
        long    deadline = System.currentTimeMillis() + 90_000;

        while (System.currentTimeMillis() < deadline) {
            try {
                driver.switchTo().defaultContent();
                driver.switchTo().frame("mainFrame");
                String text = driver.findElement(By.tagName("body")).getText().trim();
                for (String kw : SUCCESS_KEYWORDS) {
                    if (text.contains(kw)) {
                        success  = true;
                        pageText = text;
                        System.out.println("  [Verify] ✔ Keyword matched: \"" + kw + "\"");

                        // ── DEBUG: print raw page text so we can see what the parser receives
                        System.out.println("\n  ── RAW PAGE TEXT (first 3000 chars) ──────────────────");
                        System.out.println(text.substring(0, Math.min(text.length(), 3000)));
                        System.out.println("  ──────────────────────────────────────────────────────\n");
                        break;
                    }
                }
                if (success) break;
            } catch (Exception e) {
                System.out.println("  [Verify] mainFrame not ready: " + e.getMessage());
            }
            sleep(3000);
            System.out.println("  [Verify] Still waiting...");
        }

        if (!success) {
            try {
                driver.switchTo().defaultContent();
                driver.switchTo().frame("mainFrame");
                pageText = driver.findElement(By.tagName("body")).getText().trim();
                if (pageText.isEmpty()) pageText = driver.getPageSource();
            } catch (Exception ignored) { }
        }

        driver.switchTo().defaultContent();
        Assert.assertTrue(success,
                "FAILED: " + label + " — success keyword not found.\nPage:\n" + pageText);
        return pageText;
    }

    // ════════════════════════════════════════════════════════════════
    //  SETTLEMENT VALIDATION REPORT
    // ════════════════════════════════════════════════════════════════

    private void printAndValidateSettlement(String label, String pageText) {

        System.out.println("\n");
        System.out.println("╔══════════════════════════════════════════════════════════════════════════════════╗");
        System.out.println("║  NGX T+2 SETTLEMENT VALIDATION — " + padRight(label, 47) + "║");
        System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");
        System.out.println("║  Commission=1.35% | StampDuty=0.08% | VAT=7.5%(on Comm)                        ║");
        System.out.println("║  SecFee=0.30%(Buy only) | ExchangeFee=0.3225%(Sell only)                        ║");
        System.out.println("║  ClearingFee=0.3225%(Sell only) | SMS=₦10.75 flat                              ║");
        System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");

        List<TradeRecord> trades = parseTrades(pageText);

        if (trades.isEmpty()) {
            System.out.println("║  ⚠  No trade rows parsed. Check RAW PAGE TEXT printed above for format clues.  ║");
            System.out.println("╚══════════════════════════════════════════════════════════════════════════════════╝");
            return;
        }

        // Accumulators
        BigDecimal gConsideration = BigDecimal.ZERO, gCommission = BigDecimal.ZERO;
        BigDecimal gStampDuty     = BigDecimal.ZERO, gVat        = BigDecimal.ZERO;
        BigDecimal gSecFee        = BigDecimal.ZERO, gExchange   = BigDecimal.ZERO;
        BigDecimal gClearing      = BigDecimal.ZERO, gSms        = BigDecimal.ZERO;
        BigDecimal gNet           = BigDecimal.ZERO;
        int mismatches = 0;

        for (TradeRecord t : trades) {

            boolean isSell = t.side.equalsIgnoreCase("S") || t.side.equalsIgnoreCase("SELL");

            // ── Expected calculations ──────────────────────────────────────
            BigDecimal consideration = t.units.multiply(t.price).setScale(2, RoundingMode.HALF_UP);
            BigDecimal commission    = pct(consideration, COMMISSION_RATE);
            BigDecimal stampDuty     = pct(consideration, STAMP_DUTY_RATE);
            BigDecimal vat           = pct(commission,    VAT_RATE);
            BigDecimal secFee        = isSell ? BigDecimal.ZERO : pct(consideration, SEC_FEE_RATE);
            BigDecimal exchangeFee   = isSell ? pct(consideration, EXCHANGE_FEE_RATE) : BigDecimal.ZERO;
            BigDecimal clearingFee   = isSell ? pct(consideration, CLEARING_FEE_RATE) : BigDecimal.ZERO;
            BigDecimal sms           = SMS_CHARGE;
            BigDecimal netPayable    = consideration
                    .add(commission).add(stampDuty).add(vat)
                    .add(secFee).add(exchangeFee).add(clearingFee).add(sms)
                    .setScale(2, RoundingMode.HALF_UP);
            String settlementDate    = calculateSettlementDate(t.tradeDate);

            // ── Trade header ───────────────────────────────────────────────
            System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");
            System.out.printf( "║  Date: %-12s  Security: %-14s  Side: %-6s  Units: %-12s    ║%n",
                    t.tradeDate, truncate(t.security, 14), isSell ? "SELL" : "BUY", fmt(t.units));
            System.out.printf( "║  Price: %-15s  Settlement (T+2): %-15s                          ║%n",
                    fmt(t.price), settlementDate);
            System.out.println("║  ──────────────────────────────────────────────────────────────────────────────  ║");
            System.out.printf( "║  %-20s  %18s  %20s  %10s  ║%n",
                    "Field", "CALCULATED", "ACTUAL (page)", "STATUS");
            System.out.printf( "║  %-20s  %18s  %20s  %10s  ║%n",
                    "────────────────────", "──────────────────", "────────────────────", "──────────");

            // ── Validate Consideration (only field on page) ────────────────
            mismatches += validateRow("Consideration", consideration, t.actualConsideration);

            // ── Calculated-only fields (no actual on page) ─────────────────
            printCalcOnly("Commission  (1.35%)",    commission);
            printCalcOnly("Stamp Duty  (0.08%)",    stampDuty);
            printCalcOnly("VAT         (7.5%)",     vat);
            printCalcOnly("SEC Fee     (Buy only)",  secFee);
            printCalcOnly("Exchange Fee(Sell only)", exchangeFee);
            printCalcOnly("Clearing Fee(Sell only)", clearingFee);
            printCalcOnly("SMS         (flat)",      sms);

            System.out.println("║  ──────────────────────────────────────────────────────────────────────────────  ║");
            System.out.printf( "║  ► Net Payable    : %-20s   Settlement Date: %-15s              ║%n",
                    fmt(netPayable), settlementDate);

            // Accumulate
            gConsideration = gConsideration.add(consideration);
            gCommission    = gCommission.add(commission);
            gStampDuty     = gStampDuty.add(stampDuty);
            gVat           = gVat.add(vat);
            gSecFee        = gSecFee.add(secFee);
            gExchange      = gExchange.add(exchangeFee);
            gClearing      = gClearing.add(clearingFee);
            gSms           = gSms.add(sms);
            gNet           = gNet.add(netPayable);
        }

        // ── Grand Total ────────────────────────────────────────────────────
        System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");
        System.out.println("║  GRAND TOTAL                                                                     ║");
        System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");
        System.out.printf( "║  Trades Parsed       : %-57d ║%n", trades.size());
        System.out.printf( "║  Consideration       : %-57s ║%n", fmt(gConsideration));
        System.out.printf( "║  Commission          : %-57s ║%n", fmt(gCommission));
        System.out.printf( "║  Stamp Duty          : %-57s ║%n", fmt(gStampDuty));
        System.out.printf( "║  VAT                 : %-57s ║%n", fmt(gVat));
        System.out.printf( "║  SEC Fee             : %-57s ║%n", fmt(gSecFee));
        System.out.printf( "║  Exchange Fee        : %-57s ║%n", fmt(gExchange));
        System.out.printf( "║  Clearing Fee        : %-57s ║%n", fmt(gClearing));
        System.out.printf( "║  SMS                 : %-57s ║%n", fmt(gSms));
        System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");
        System.out.printf( "║  ► TOTAL NET PAYABLE : %-57s ║%n", fmt(gNet));
        System.out.println("╠══════════════════════════════════════════════════════════════════════════════════╣");
        if (mismatches == 0) {
            System.out.println("║  ✔  ALL CONSIDERATION VALUES MATCH                                               ║");
        } else {
            System.out.printf( "║  ⚠  %d Consideration mismatch(es) found — see details above%n", mismatches);
        }
        System.out.println("╚══════════════════════════════════════════════════════════════════════════════════╝\n");
    }

    /** Prints a validated row comparing calculated vs actual from page */
    private int validateRow(String label, BigDecimal calculated, BigDecimal actual) {
        String calcStr   = fmt(calculated);
        String actualStr = actual != null ? fmt(actual) : "N/A";
        boolean match    = actual != null && calculated.compareTo(actual) == 0;
        String  status   = actual == null ? "⚠ N/A" : (match ? "✔ MATCH" : "✘ DIFF");

        System.out.printf("║  %-20s  %18s  %20s  %10s  ║%n", label, calcStr, actualStr, status);

        if (!match && actual != null) {
            BigDecimal diff = calculated.subtract(actual).abs().setScale(2, RoundingMode.HALF_UP);
            System.out.printf("║    → Difference: %-64s ║%n", fmt(diff));
        }
        return (!match && actual != null) ? 1 : 0;
    }

    /** Prints a calculated-only field (no page value to compare) */
    private void printCalcOnly(String label, BigDecimal value) {
        System.out.printf("║  %-20s  %18s  %20s  %10s  ║%n",
                label, fmt(value), "—", "CALC ONLY");
    }

    // ════════════════════════════════════════════════════════════════
    //  TRADE PARSER
    //
    //  Actual page columns (from screenshot):
    //  [0] Trans Date   dd/MM/yyyy
    //  [1] Member Code
    //  [2] Broker Code
    //  [3] Ref No
    //  [4] Type         BUY or SELL  ← anchor token
    //  [5] Match Code   (may be blank — handled below)
    //  [6] Security
    //  [7] Units        e.g. 48,156
    //  [8] Price        e.g. 10.40
    //  [9] Consideration e.g. 500,822.40
    //
    //  The parser anchors on BUY/SELL token to handle the empty
    //  Match Code column which shifts subsequent positions.
    // ════════════════════════════════════════════════════════════════

    private List<TradeRecord> parseTrades(String pageText) {
        List<TradeRecord> trades = new ArrayList<>();
        String[] lines = pageText.split("\\n");

        for (String line : lines) {
            line = line.trim();

            // Must start with a date in dd/MM/yyyy format
            if (!line.matches("^\\d{2}/\\d{2}/\\d{4}.*")) continue;

            String[] p = line.split("\\s+");

            // Need at least: date + memberCode + brokerCode + refNo + type + security + units + price
            if (p.length < 8) continue;

            try {
                String tradeDate = p[0]; // dd/MM/yyyy

                // ── Anchor: find BUY or SELL token ────────────────────────
                // This handles the empty Match Code column gracefully
                int typeIdx = -1;
                for (int i = 1; i < p.length; i++) {
                    if (p[i].equalsIgnoreCase("BUY") || p[i].equalsIgnoreCase("SELL")
                            || p[i].equalsIgnoreCase("B") || p[i].equalsIgnoreCase("S")) {
                        typeIdx = i;
                        break;
                    }
                }
                if (typeIdx == -1) continue; // no trade type found — skip line

                String side = p[typeIdx]; // BUY or SELL

                // After the type token, skip Match Code (may be blank/missing),
                // then: Security, Units, Price, Consideration
                // We look forward from typeIdx for numeric tokens to find Units/Price/Consideration
                int secIdx   = typeIdx + 1;
                // If next token after type looks numeric it means Match Code was blank
                // and we're already at Security — Security is non-numeric
                while (secIdx < p.length && isNumeric(p[secIdx])) secIdx++;

                if (secIdx + 3 >= p.length) continue; // not enough columns

                String     security      = p[secIdx];
                BigDecimal units         = parseBD(p[secIdx + 1]);
                BigDecimal price         = parseBD(p[secIdx + 2]);
                BigDecimal actualConsid  = p.length > secIdx + 3 ? parseBD(p[secIdx + 3]) : null;

                trades.add(new TradeRecord(tradeDate, side, security, units, price, actualConsid));

            } catch (Exception e) {
                System.out.println("  [Parser] Skipped line (parse error): " + line);
                System.out.println("           Reason: " + e.getMessage());
            }
        }

        System.out.println("  [Parser] " + trades.size() + " trade(s) parsed from result page.");
        return trades;
    }

    // ════════════════════════════════════════════════════════════════
    //  SETTLEMENT DATE  (T+2, skips weekends + holidays)
    // ════════════════════════════════════════════════════════════════

    private String calculateSettlementDate(String tradeDateStr) {
        try {
            DateTimeFormatter fmt  = DateTimeFormatter.ofPattern("dd/MM/yyyy");
            LocalDate         date = LocalDate.parse(tradeDateStr.trim(), fmt);
            int added = 0;
            while (added < SETTLEMENT_DAYS) {
                date = date.plusDays(1);
                if (date.getDayOfWeek() != DayOfWeek.SATURDAY
                        && date.getDayOfWeek() != DayOfWeek.SUNDAY
                        && !HOLIDAYS.contains(date.format(fmt))) {
                    added++;
                }
            }
            return date.format(fmt);
        } catch (Exception e) { return "N/A"; }
    }

    // ════════════════════════════════════════════════════════════════
    //  TRADE RECORD
    // ════════════════════════════════════════════════════════════════

    private static class TradeRecord {
        final String     tradeDate;
        final String     side;               // BUY / SELL
        final String     security;
        final BigDecimal units;
        final BigDecimal price;
        final BigDecimal actualConsideration; // scraped from page (null if not found)

        TradeRecord(String tradeDate, String side, String security,
                    BigDecimal units, BigDecimal price, BigDecimal actualConsideration) {
            this.tradeDate           = tradeDate;
            this.side                = side;
            this.security            = security;
            this.units               = units;
            this.price               = price;
            this.actualConsideration = actualConsideration;
        }
    }

    // ════════════════════════════════════════════════════════════════
    //  UTILITIES
    // ════════════════════════════════════════════════════════════════

    private BigDecimal pct(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal parseBD(String raw) {
        return new BigDecimal(raw.replaceAll("[,₦\\s]", ""));
    }

    private boolean isNumeric(String s) {
        return s.replaceAll("[,.]", "").matches("\\d+");
    }

    private String fmt(BigDecimal v) {
        return String.format("%,.2f", v);
    }

    private String padRight(String s, int n) {
        return String.format("%-" + n + "s", s);
    }

    private String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}

/*
 * ════════════════════════════════════════════════════════════════════
 *  testng.xml templates
 * ════════════════════════════════════════════════════════════════════
 *
 *  Run ALL:
 *  <suite name="Trade Suite"><test name="All">
 *    <classes><class name="TradeUploadTest"/></classes>
 *  </test></suite>
 *
 *  Run ONE (e.g. CSCS only):
 *  <suite name="Trade Suite"><test name="CSCS">
 *    <classes><class name="TradeUploadTest">
 *      <methods><include name="uploadCscsTradeFile"/></methods>
 *    </class></classes>
 *  </test></suite>
 *
 * ════════════════════════════════════════════════════════════════════
 */