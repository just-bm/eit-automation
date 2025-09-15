import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public class Main {
    public static void main(String[] args) throws Exception {
        FileInputStream fis = new FileInputStream("APPLICATION1.xlsx");
        Workbook workbook = new XSSFWorkbook(fis);
        Sheet sheet = workbook.getSheetAt(0); // First sheet: SETUP

        TestExecutor executor = new TestExecutor();
        int totalTests = 0;
        int passedTests = 0;
        int failedTests = 0;
        
        // Lists to store names of passed and failed tests
        List<String> passedTestNames = new ArrayList<>();
        List<String> failedTestNames = new ArrayList<>();

        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row == null) continue;

            Cell testCaseCell = row.getCell(2); // Column C = Test Case Name
            Cell stepBlockCell = row.getCell(4); // Column E = Step Block

            if (testCaseCell == null || stepBlockCell == null) continue;

            String testCaseName = testCaseCell.getStringCellValue().trim();
            String stepBlock = stepBlockCell.getStringCellValue().trim();

            System.out.println("\n=== 🧪 Running: " + testCaseName + " ===");
            List<TestStep> steps = StepParser.parseSteps(stepBlock);

            if (steps.isEmpty()) {
                System.out.println("❌ No valid steps parsed! Test is auto-failed.");
                System.out.println("❓ StepBlock was: " + stepBlock);
                failedTests++;
                totalTests++;
                failedTestNames.add(testCaseName);
                continue;
            }

            for (TestStep step : steps) {
                System.out.println("🔹 " + step);
            }

            boolean passed = executor.run(steps);
            totalTests++;

            if (passed) {
                System.out.println("✅ " + testCaseName + " PASSED");
                passedTests++;
                passedTestNames.add(testCaseName);
            } else {
                System.out.println("❌ " + testCaseName + " FAILED");
                failedTests++;
                failedTestNames.add(testCaseName);
            }
        }

        workbook.close();
        executor.close();

        // Print final summary with detailed pass/fail lists
        System.out.println("\n=== 🏁 TEST EXECUTION SUMMARY ===");
        System.out.println("📊 Total Tests Run: " + totalTests);
        System.out.println("✅ Passed: " + passedTests);
        System.out.println("❌ Failed: " + failedTests);
        System.out.println("🎯 Success Rate: " + 
            (totalTests > 0 ? String.format("%.2f%%", (passedTests * 100.0 / totalTests)) : "N/A"));
        
        // Print passed test cases
        System.out.println("\n✅ PASSED TEST CASES:");
        if (passedTestNames.isEmpty()) {
            System.out.println("(No tests passed)");
        } else {
            passedTestNames.forEach(name -> System.out.println(" - " + name));
        }
        
        // Print failed test cases
        System.out.println("\n❌ FAILED TEST CASES:");
        if (failedTestNames.isEmpty()) {
            System.out.println("(No tests failed)");
        } else {
            failedTestNames.forEach(name -> System.out.println(" - " + name));
        }
    }
}