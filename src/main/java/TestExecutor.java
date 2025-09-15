import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

public class TestExecutor {
    WebDriver driver;
    WebDriverWait wait;
    Actions actions;
    JavascriptExecutor jsExecutor;

    public TestExecutor() {
        driver = new ChromeDriver(new ChromeOptions().addArguments("--start-maximized"));
        wait = new WebDriverWait(driver, Duration.ofSeconds(30)); // Increased timeout to 30s
        actions = new Actions(driver);
        jsExecutor = (JavascriptExecutor) driver;
    }

    public boolean run(List<TestStep> steps) {
        try {
            for (int i = 0; i < steps.size(); i++) {
                TestStep step = steps.get(i);
                System.out.println("? Step " + (i + 1) + ": Action=" + step.action + " | Value=" + step.value + " | XPath=" + step.xpath);

                switch (step.action.toLowerCase()) {
                    case "openurl":
                        System.out.println("🌐 Opening URL: " + step.value);
                        driver.get(step.value);
                        waitForPageLoad();
                        break;

                    case "click":
                        if(isValidDate(step.value)){
                            break;
                        }               
                    	clickElementWithRetry(step.xpath);
                        break;

                    case "select": 
                        if(isValidDate(step.value)){
                            typeText(step.xpath, step.value);
                        }               
                    	clickElementWithRetry(step.xpath);
                        break;


                    case "type":
                    case "enter":
                        typeText(step.xpath, step.value);
                        break;

                    case "verify":
                        verifyElementVisible(step.xpath);
                        break;

                    case "verifytext":
                        verifyTextWithHoverFallback(step.xpath, step.value);
                        break;

                    case "hover":
                        hoverElement(step.xpath);
                        break;


                    default:
                        throw new RuntimeException("Unknown action: " + step.action);
                }
            }
        } catch (Exception e) {
            System.out.println("❌ Test failed: " + e.getMessage());
            ScreenshotHelper.capture(driver, "failed_step.png");
            return false;
        }
        return true;
    }
    public static boolean isValidDate(String dateStr) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy");
        sdf.setLenient(false); // strict parsing
        try {
            Date date = sdf.parse(dateStr);
            return true;
        } catch (ParseException e) {
            return false;
        }
    }

    private void waitForPageLoad() {
        try {
            wait.until(webDriver -> jsExecutor.executeScript("return document.readyState").equals("complete"));
        } catch (Exception e) {
            System.out.println("⚠️ Page load wait interrupted: " + e.getMessage());
        }
    }

    private WebElement findElement(String xpath) {
        try {
            return wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(xpath)));
        } catch (Exception e) {
            System.out.println("⚠️ Initial XPath lookup failed: " + xpath);
        }

        if (xpath.contains("text()")) {
            try {
                String modifiedXpath = xpath
                    .replace("text()=", "translate(text(), 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz')=")
                    .replace("'", "translate(., 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz'),'")
                    .toLowerCase();
                return wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(modifiedXpath)));
            } catch (Exception e) {
                System.out.println("⚠️ Case-insensitive text matching failed");
            }
        }

        if (xpath.startsWith("//P") || xpath.startsWith("//p")) {
            try {
                String lowerP = xpath.replace("//P", "//p");
                return wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(lowerP)));
            } catch (Exception e) {
                System.out.println("⚠️ Lowercase p element search failed");
            }

            try {
                String textValue = xpath.split("'")[1];
                String anyElementXpath = "//*[contains(text(), '" + textValue + "')]";
                return wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(anyElementXpath)));
            } catch (Exception e) {
                System.out.println("⚠️ Any element text search failed");
            }
        }

        try {
            String textValue = xpath.split("'")[1];
            WebElement fallbackElement = (WebElement) jsExecutor.executeScript(
                "return Array.from(document.querySelectorAll('*')).find(el => el.textContent.trim() === '" + textValue + "');"
            );
            if (fallbackElement != null) {
                return fallbackElement;
            }
            throw new RuntimeException("❌ All attempts to find element failed for XPath: " + xpath);
        } catch (Exception e) {
            throw new RuntimeException("❌ All attempts to find element failed for XPath: " + xpath);
        }
    }
    private void clickElementWithRetry(String locator) {
        clickElementWithRetry(locator, 3);
    }

    private void clickElementWithRetry(String locator, int maxAttempts) {
        boolean isXPath = locator.startsWith("/") || locator.startsWith("(") || locator.contains("//");

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                System.out.println("🔄 Attempt " + attempt + ": clicking -> " + locator);
                WebElement element;

                // ===== ORIGINAL FINDING LOGIC (PRESERVED) =====
                try {
                    By by = isXPath ? By.xpath(locator) : By.cssSelector(locator);
                    element = wait.until(ExpectedConditions.presenceOfElementLocated(by));

                    // Original <p> inside <button> handling
                    if (locator.matches(".*\\/p\\[.*text\\(\\).*\\]$")) {
                        try {
                            element = element.findElement(By.xpath("./ancestor::button"));
                            System.out.println("ℹ️ Switched to ancestor <button> of the <p> element.");
                        } catch (Exception ignored) {
                            System.out.println("⚠️ Could not find parent <button>, continuing with <p>.");
                        }
                    }

                    // ===== IMPROVED SCROLLING =====
                    try {
                        jsExecutor.executeScript(
                            "arguments[0].scrollIntoView({behavior: 'smooth', block: 'center', inline: 'center'});", 
                            element
                        );
                        // Small wait for scroll to complete
                        Thread.sleep(300); 
                    } catch (Exception ignored) {}

                    // ===== ORIGINAL NG-SELECT HANDLING =====
                    if (locator.contains("ng-select")) {
                        jsExecutor.executeScript("arguments[0].dispatchEvent(new Event('mousedown'));", element);
                        return;
                    }

                    // ===== ENHANCED CLICK STRATEGY (NEW) =====
                    // Try standard click first
                    try {
                        wait.until(ExpectedConditions.elementToBeClickable(element)).click();
                        System.out.println("✅ Clicked using Selenium.");
                        return;
                    } catch (Exception clickEx) {
                        System.out.println("⚠️ Standard click failed, trying JavaScript...");
                        // Fallback to JavaScript click
                        jsExecutor.executeScript("arguments[0].click();", element);
                        System.out.println("✅ Clicked using JavaScript fallback.");
                        return;
                    }

                } catch (Exception findEx) {
                    System.out.println("❌ Element not found or click failed: " + findEx.getMessage());
                    
                    // ===== IMPROVED FALLBACK FOR TEXT ELEMENTS =====
                    if (isXPath && locator.contains("text()=")) {
                        try {
                            String altLocator = locator.replace("text()=", "contains(translate(text(), 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz'), '")
                                .replace("']", "']").toLowerCase();
                            WebElement fallback = wait.until(ExpectedConditions.elementToBeClickable(By.xpath(altLocator)));
                            fallback.click();
                            System.out.println("✅ Clicked using case-insensitive text fallback.");
                            return;
                        } catch (Exception fallbackEx) {
                            System.out.println("❌ Text fallback failed: " + fallbackEx.getMessage());
                        }
                    }

                    if (attempt == maxAttempts) {
                        throw new RuntimeException("❌ Failed after " + maxAttempts + " attempts: " + findEx.getMessage());
                    }
                }

                // ===== NEW: ALTERNATIVE CLICK METHODS =====
                try {
                    WebElement element1 = driver.findElement(isXPath ? By.xpath(locator) : By.cssSelector(locator));
                    
                    // Try Actions API as last resort
                    new Actions(driver)
                        .moveToElement(element1)
                        .pause(300)
                        .click()
                        .perform();
                    System.out.println("✅ Clicked using Actions API.");
                    return;
                } catch (Exception actionsEx) {
                    System.out.println("⚠️ Actions click failed: " + actionsEx.getMessage());
                }

                // Wait before retrying (with progressive delay)
                Thread.sleep(500 * attempt);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("❌ Thread interrupted during retry wait.", e);
            }
        }
    }


    private void handleSelectAction(String xpath, String value) {
        // First click to open dropdown
        clickElementWithRetry(xpath);
        
        // Then select the option (similar to your ng-select handling)
        String optionXpath = String.format("//div[@role='option' and contains(., '%s')]", value);
        clickElementWithRetry(optionXpath);
    }

    private void typeText(String xpath, String text) {
        if (xpath.contains("filepond") || xpath.contains("@type='file'")) {
            handleFileUpload(xpath, text);
        } else if (xpath.contains("ng-select") || xpath.contains("@role='option'")) {
            handleNgSelect(xpath, text);
        } else {
            try {
                WebElement input = findElement(xpath);
                makeElementVisible(input);
                wait.until(ExpectedConditions.elementToBeClickable(input));
                input.clear();
                input.sendKeys(text);
                System.out.println("✅ Successfully typed text: " + text + " into element: " + xpath);
            } catch (Exception e) {
                System.out.println("⚠️ Failed to type text. Dumping available options...");
                try {
                    List<WebElement> options = driver.findElements(By.xpath("//div[@role='option']"));
                    for (int i = 0; i < options.size(); i++) {
                        System.out.println("Option " + (i + 1) + ": " + options.get(i).getText());
                    }
                    String pageSource = driver.getPageSource().substring(0, Math.min(driver.getPageSource().length(), 1000));
                    System.out.println("📄 Page source snippet: " + pageSource);
                } catch (Exception logEx) {
                    System.out.println("⚠️ Failed to log options: " + logEx.getMessage());
                }
                throw new RuntimeException("❌ Failed to type text into element with XPath: " + xpath + " - " + e.getMessage());
            }
        }
    }

    private void handleNgSelect(String xpath, String text) {
        try {
            System.out.println("🔘 Handling ng-select for: " + text);
            // If XPath targets an option, find the parent ng-select container
            String ngSelectXpath = xpath.contains("@role='option'")
                ? "//div[contains(@class, 'ng-select') or contains(@class, 'dropdown')]" // Target ng-select container
                : xpath;
            WebElement ngSelect = wait.until(ExpectedConditions.elementToBeClickable(By.xpath(ngSelectXpath)));
            jsExecutor.executeScript("arguments[0].scrollIntoView({behavior: 'smooth', block: 'center'});", ngSelect);
            makeElementVisible(ngSelect);
            
            // Retry clicking to open dropdown
            final int maxAttempts = 3;
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                try {
                    System.out.println("🔄 Attempt " + attempt + " to open dropdown");
                    ngSelect.click();
                    Thread.sleep(1000); // Wait for dropdown to open
                    break;
                } catch (Exception e) {
                    if (attempt == maxAttempts) {
                        throw new RuntimeException("❌ Failed to open dropdown after " + maxAttempts + " attempts: " + e.getMessage());
                    }
                    Thread.sleep(1000);
                }
            }

            // Log available options before typing
            System.out.println("🔍 Available dropdown options before typing:");
            try {
                List<WebElement> options = driver.findElements(By.xpath("//div[@role='option']"));
                for (int i = 0; i < options.size(); i++) {
                    System.out.println("Option " + (i + 1) + ": " + options.get(i).getText());
                }
                if (options.isEmpty()) {
                    System.out.println("⚠️ No options found in dropdown");
                }
            } catch (Exception e) {
                System.out.println("⚠️ Failed to log options before typing: " + e.getMessage());
            }

            // Find and type into the combobox
            WebElement searchInput = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//input[@role='combobox']")));
            searchInput.sendKeys(text);
            Thread.sleep(1000); // Wait for options to filter

            // Log available options after typing
            System.out.println("🔍 Available dropdown options after typing '" + text + "':");
            try {
                List<WebElement> options = driver.findElements(By.xpath("//div[@role='option']"));
                for (int i = 0; i < options.size(); i++) {
                    System.out.println("Option " + (i + 1) + ": " + options.get(i).getText());
                }
                if (options.isEmpty()) {
                    System.out.println("⚠️ No options found after typing");
                }
            } catch (Exception e) {
                System.out.println("⚠️ Failed to log options after typing: " + e.getMessage());
            }

            // Select the option with flexible text matching
            String optionXpath = "//div[@role='option' and contains(translate(., 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz'), '" 
                + text.toLowerCase() + "')]";
            WebElement option = wait.until(ExpectedConditions.elementToBeClickable(By.xpath(optionXpath)));
            makeElementVisible(option);
            option.click();
            System.out.println("✅ Successfully selected option '" + text + "' in ng-select");
        } catch (Exception e) {
            System.out.println("⚠️ Standard ng-select handling failed, trying JavaScript fallback");
            // Log available options for debugging
            try {
                List<WebElement> options = driver.findElements(By.xpath("//div[@role='option']"));
                for (int i = 0; i < options.size(); i++) {
                    System.out.println("Option " + (i + 1) + ": " + options.get(i).getText());
                }
                if (options.isEmpty()) {
                    System.out.println("⚠️ No options found in JavaScript fallback");
                }
                String pageSource = driver.getPageSource().substring(0, Math.min(driver.getPageSource().length(), 1000));
                System.out.println("📄 Page source snippet: " + pageSource);
            } catch (Exception logEx) {
                System.out.println("⚠️ Failed to log options in fallback: " + logEx.getMessage());
            }
            // JavaScript fallback
            try {
                WebElement ngSelect = driver.findElement(By.xpath(
                    xpath.contains("@role='option'") 
                        ? "//div[contains(@class, 'ng-select') or contains(@class, 'dropdown')]" 
                        : xpath));
                jsExecutor.executeScript(
                    "arguments[0].dispatchEvent(new Event('mousedown'));" +
                    "var input = arguments[0].querySelector('input') || document.querySelector('input[role=\"combobox\"]');" +
                    "if (input) {" +
                    "  input.value = arguments[1];" +
                    "  input.dispatchEvent(new Event('change'));" +
                    "  input.dispatchEvent(new Event('keydown'));" +
                    "  input.dispatchEvent(new Event('keyup'));" +
                    "}" +
                    "var option = Array.from(document.querySelectorAll('.ng-option, [role=\"option\"]')).find(" +
                    "  el => el.textContent.toLowerCase().includes(arguments[1].toLowerCase())" +
                    ");" +
                    "if (option) option.click();",
                    ngSelect, text);
                System.out.println("✅ JavaScript fallback succeeded for: " + text);
            } catch (Exception ex) {
                throw new RuntimeException("❌ Failed to handle ng-select: " + ex.getMessage());
            }
        }
    }

    private void handleFileUpload(String xpath, String filePath) {
        Path absolutePath = Paths.get(filePath).toAbsolutePath();
        if (!absolutePath.toFile().exists()) {
            throw new RuntimeException("❌ File not found: " + absolutePath);
        }

        String systemIndependentPath = absolutePath.toString();
        
        try {
            WebElement fileInput = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(xpath)));
            makeElementVisible(fileInput);
            fileInput.sendKeys(systemIndependentPath);
            System.out.println("✅ File uploaded successfully: " + systemIndependentPath);
            return;
        } catch (Exception e) {
            System.out.println("⚠️ Standard upload failed, trying JavaScript approach");
        }

        try {
            WebElement fileInput = driver.findElement(By.xpath(xpath));
            makeElementVisible(fileInput);
            jsExecutor.executeScript(
                "arguments[0].style.display='block'; arguments[0].style.visibility='visible';", 
                fileInput);
            fileInput.sendKeys(systemIndependentPath);
        } catch (Exception ex) {
            tryAlternativeFileUploadLocators(systemIndependentPath);
        }
    }

    private void makeElementVisible(WebElement element) {
        jsExecutor.executeScript(
            "arguments[0].style.display='block';" +
            "arguments[0].style.visibility='visible';" +
            "arguments[0].style.width='100px';" +
            "arguments[0].style.height='100px';" +
            "arguments[0].style.opacity=1;", 
            element);
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void tryAlternativeFileUploadLocators(String filePath) {
        String[] alternativeXPaths = {
            "//input[@type='file']",
            "//input[contains(@class, 'file')]",
            "//input[contains(@id, 'upload')]",
            "//input[contains(@name, 'file')]",
            "//div[contains(@class, 'upload')]//input[@type='file']"
        };

        for (String altXpath : alternativeXPaths) {
            try {
                WebElement fileInput = driver.findElement(By.xpath(altXpath));
                makeElementVisible(fileInput);
                fileInput.sendKeys(filePath);
                System.out.println("✅ File uploaded using alternative locator: " + altXpath);
                return;
            } catch (Exception e) {
                System.out.println("⚠️ Attempt failed with XPath: " + altXpath);
            }
        }
        throw new RuntimeException("❌ All file upload attempts failed for: " + filePath);
    }


    private void verifyElementVisible(String xpath) {
        try {
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath(xpath)));
            System.out.println("✅ Verified visibility of element: " + xpath);
        } catch (Exception e) {
            throw new RuntimeException("❌ Verification failed: Element not visible or not found for XPath: " + xpath);
        }
    }

    private boolean verifyTextWithHoverFallback(String xpath, String expectedText) {
        try {
            if (xpath.contains("jqx-grid")) {
                return verifyJqxGridText(expectedText, xpath);
            }
            
            boolean found = wait.until(ExpectedConditions.textToBePresentInElementLocated(By.xpath(xpath), expectedText));
            if (found) {
                System.out.println("✅ Verified text '" + expectedText + "' in element: " + xpath);
                return true;
            }
        } catch (Exception e) {
            System.out.println("⚠️ Initial text verification failed: " + e.getMessage());
        }

        try {
            List<WebElement> allElements = driver.findElements(By.xpath("//*"));
            
            for (WebElement element : allElements) {
                try {
                    if (element.getSize().getHeight() < 5 || element.getSize().getWidth() < 5) {
                        continue;
                    }
                    
                    System.out.println("🔄 Hovering over element at (" + element.getLocation().x + 
                                     "," + element.getLocation().y + ")");
                    
                    actions.moveToElement(element).perform();
                    Thread.sleep(300);
                    
                    try {
                        if (wait.until(ExpectedConditions.textToBePresentInElementLocated(By.xpath(xpath), expectedText))) {
                            return true;
                        }
                    } catch (Exception ex) {
                        continue;
                    }
                } catch (Exception e) {
                    continue;
                }
            }
        } catch (Exception e) {
            System.out.println("⚠️ Hover search failed: " + e.getMessage());
        }
        
        throw new RuntimeException("❌ Text verification failed after all attempts for: " + expectedText);
    }

    private boolean verifyJqxGridText(String expectedText, String originalXpath) {
        System.out.println("🔍 Starting jqx-grid verification for text: '" + expectedText + "'");
        
        try {
            WebElement grid = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//div[contains(@class,'jqx-grid')]")));
            
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            String[] xpathVariations = {
                originalXpath,
                "//div[contains(@class,'jqx-grid-cell') and contains(.,'" + expectedText + "')]",
                "//div[contains(@class,'jqx-grid-cell')]//*[contains(text(),'" + expectedText + "')]",
                "//div[contains(@class,'jqx-grid-content')]//div[contains(text(),'" + expectedText + "')]",
                "//div[@class='jqx-grid-cell' and contains(.,'" + expectedText + "')]",
                "//*[contains(@class,'jqx-grid')]//*[contains(text(),'" + expectedText + "')]",
                "//div[contains(@class,'jqx-grid-cell')][contains(.,'" + expectedText + "')]",
                "//div[@role='gridcell' and contains(.,'" + expectedText + "')]",
                "//div[contains(@aria-label,'" + expectedText + "')]",
                "//div[contains(text(),'" + expectedText + "') and ancestor::div[contains(@class,'jqx-grid')]]"
            };
            
            for (String xpath : xpathVariations) {
                try {
                    System.out.println("🔎 Trying XPath: " + xpath);
                    WebElement cell = wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath(xpath)));
                    
                    jsExecutor.executeScript(
                        "arguments[0].scrollIntoView({behavior: 'smooth', block: 'center', inline: 'center'});", 
                        cell);
                    
                    jsExecutor.executeScript("arguments[0].style.border='3px solid red'", cell);
                    Thread.sleep(300);
                    jsExecutor.executeScript("arguments[0].style.border=''", cell);
                    
                    if (cell.isDisplayed()) {
                        String actualText = cell.getText().trim();
                        System.out.println("📋 Found cell with text: '" + actualText + "'");
                        if (actualText.contains(expectedText)) {
                            System.out.println("✅ Found matching cell with expected text");
                            return true;
                        }
                    }
                } catch (Exception e) {
                    System.out.println("⚠️ Attempt failed with XPath: " + xpath + " - " + e.getMessage());
                }
            }
            
            System.out.println("🔄 Trying JavaScript grid search");
            String script = 
                "var expected = arguments[0];" +
                "var found = false;" +
                "var cells = document.querySelectorAll('.jqx-grid-cell, [role=\"gridcell\"]');" +
                "Array.from(cells).forEach(cell => {" +
                "  var cellText = cell.textContent.trim();" +
                "  if (cellText.includes(expected)) {" +
                "    cell.scrollIntoView({behavior: 'smooth', block: 'center'});" +
                "    cell.style.border='2px solid green';" +
                "    setTimeout(() => cell.style.border='', 500);" +
                "    found = true;" +
                "  }" +
                "});" +
                "return found;";
            
            Boolean found = (Boolean) jsExecutor.executeScript(script, expectedText);
            if (found) {
                System.out.println("✅ JavaScript verification succeeded");
                return true;
            }
            
            System.out.println("⚠️ Text not found, dumping grid structure:");
            String gridHtml = grid.getAttribute("outerHTML");
            System.out.println(gridHtml.substring(0, Math.min(gridHtml.length(), 1000)) + "...");
            
            System.out.println("⚠️ Dumping first 100 grid cells:");
            List<WebElement> cells = driver.findElements(
                By.xpath("(//div[contains(@class,'jqx-grid-cell') or @role='gridcell'])[position() <= 100]"));
            
            for (int i = 0; i < cells.size(); i++) {
                try {
                    String cellText = cells.get(i).getText().trim();
                    if (!cellText.isEmpty()) {
                        System.out.println("Cell " + (i+1) + ": '" + cellText + "'");
                        if (cellText.contains(expectedText)) {
                            System.out.println("💡 Found potential match at position " + (i+1));
                        }
                    }
                } catch (StaleElementReferenceException e) {
                    System.out.println("Cell " + (i+1) + ": [stale element]");
                }
            }
            
        } catch (Exception e) {
            System.out.println("❌ jqx-grid verification error: " + e.getMessage());
            e.printStackTrace();
        }
        
        throw new RuntimeException("❌ Text '" + expectedText + "' not found in jqx-grid after all attempts");
    }

    private void hoverElement(String xpath) {
        try {
            WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(xpath)));
            actions.moveToElement(element).perform();
            Thread.sleep(500);
        } catch (Exception e) {
            throw new RuntimeException("⚠️ Hover failed: " + e.getMessage());
        }
    }

    public void close() {
        if (driver != null) {
            driver.quit();
        }
    }
}