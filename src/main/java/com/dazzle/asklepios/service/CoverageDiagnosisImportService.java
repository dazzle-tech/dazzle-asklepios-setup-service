package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.ICDDiagnosis;
import com.dazzle.asklepios.repository.ICDDiagnosisRepository;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageDiagnosisImportResultVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageDiagnosisRefVM;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Imports diagnoses for the coverage rule pop-ups from an Excel sheet with one column:
 * the ICD diagnosis code. Codes found in the ICD catalog are returned for the pop-up;
 * codes that do not exist are returned separately so the user is told they were not saved.
 *
 * <p>The template is built on each download: the first sheet takes the codes, and a second
 * sheet lists every diagnosis of the catalog the import checks against, so the user picks
 * codes that exist.
 */
@Service
@Transactional(readOnly = true)
public class CoverageDiagnosisImportService {

    public static final String TEMPLATE_FILE_NAME = "diagnosis-import-template.xlsx";
    static final String TEMPLATE_HEADER = "Diagnosis Code";
    static final String DIAGNOSIS_LIST_SHEET = "Diagnosis List";
    static final int MAX_CODES = 1000;
    private static final int ROWS_IN_MEMORY = 200;

    private static final String ENTITY = "coverageDiagnosisImport";
    private static final int ICD_CATEGORY_LENGTH = 3;

    private final ICDDiagnosisRepository icdDiagnosisRepository;
    private final CoverageLookupService coverageLookupService;

    public CoverageDiagnosisImportService(
            ICDDiagnosisRepository icdDiagnosisRepository,
            CoverageLookupService coverageLookupService
    ) {
        this.icdDiagnosisRepository = icdDiagnosisRepository;
        this.coverageLookupService = coverageLookupService;
    }

    /**
     * The import sheet with its "Diagnosis Code" column, and the "Diagnosis List" sheet with
     * every diagnosis in the system (code and description), read from the catalog on each download.
     * The code column offers the listed codes and warns about any other value.
     */
    public byte[] template() {
        Map<String, String> catalog = diagnosisCatalog();
        SXSSFWorkbook workbook = new SXSSFWorkbook(ROWS_IN_MEMORY);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = headerStyle(workbook);
            Sheet importSheet = workbook.createSheet("Diagnoses");
            writeHeader(importSheet, headerStyle, TEMPLATE_HEADER);
            importSheet.setColumnWidth(0, 24 * 256);
            importSheet.createFreezePane(0, 1);

            Sheet listSheet = workbook.createSheet(DIAGNOSIS_LIST_SHEET);
            writeHeader(listSheet, headerStyle, "Code", "Description");
            listSheet.setColumnWidth(0, 16 * 256);
            listSheet.setColumnWidth(1, 90 * 256);
            listSheet.createFreezePane(0, 1);
            int rowIndex = 1;
            for (Map.Entry<String, String> diagnosis : catalog.entrySet()) {
                Row row = listSheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(diagnosis.getKey());
                row.createCell(1).setCellValue(diagnosis.getValue());
            }
            if (!catalog.isEmpty()) {
                listSheet.setAutoFilter(new CellRangeAddress(0, catalog.size(), 0, 1));
                offerListedCodes(importSheet, catalog.size());
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to build the diagnosis import template.", exception);
        } finally {
            workbook.dispose();
            try {
                workbook.close();
            } catch (IOException ignored) {
                // The temporary rows are already removed by dispose.
            }
        }
    }

    /** Diagnosis codes and their descriptions, by code, each code once. */
    private Map<String, String> diagnosisCatalog() {
        Map<String, String> catalog = new LinkedHashMap<>();
        for (ICDDiagnosisRepository.DiagnosisCodeView diagnosis : icdDiagnosisRepository.findAllByOrderByIcdCodeAsc()) {
            String code = diagnosis.getIcdCode() == null ? "" : diagnosis.getIcdCode().trim();
            if (!code.isEmpty()) {
                catalog.putIfAbsent(code, cellText(description(diagnosis)));
            }
        }
        return catalog;
    }

    private static String description(ICDDiagnosisRepository.DiagnosisCodeView diagnosis) {
        String shortDescription = diagnosis.getIcdShortDescription();
        return shortDescription != null && !shortDescription.isBlank()
                ? shortDescription
                : diagnosis.getIcdFullDescription();
    }

    /** Excel refuses cell text longer than its maximum. */
    private static String cellText(String value) {
        int max = SpreadsheetVersion.EXCEL2007.getMaxTextLength();
        return value == null ? "" : value.length() > max ? value.substring(0, max) : value;
    }

    /**
     * A drop-down of the listed codes on the code column. It only warns about other values,
     * because a code written without its dot (A001 for A00.1) is still accepted by the import.
     */
    private static void offerListedCodes(Sheet importSheet, int listedCodes) {
        DataValidationHelper helper = importSheet.getDataValidationHelper();
        DataValidation validation = helper.createValidation(
                helper.createFormulaListConstraint("'" + DIAGNOSIS_LIST_SHEET + "'!$A$2:$A$" + (listedCodes + 1)),
                new CellRangeAddressList(1, MAX_CODES, 0, 0)
        );
        validation.setErrorStyle(DataValidation.ErrorStyle.WARNING);
        validation.setShowErrorBox(true);
        validation.createErrorBox("Diagnosis Code", "This code is not in the Diagnosis List sheet.");
        importSheet.addValidationData(validation);
    }

    private static CellStyle headerStyle(Workbook workbook) {
        Font bold = workbook.createFont();
        bold.setBold(true);
        CellStyle style = workbook.createCellStyle();
        style.setFont(bold);
        return style;
    }

    private static void writeHeader(Sheet sheet, CellStyle style, String... titles) {
        Row header = sheet.createRow(0);
        for (int column = 0; column < titles.length; column++) {
            header.createCell(column).setCellValue(titles[column]);
            header.getCell(column).setCellStyle(style);
        }
    }

    public CoverageDiagnosisImportResultVM importCodes(MultipartFile file) {
        List<CoverageDiagnosisRefVM> diagnoses = new ArrayList<>();
        List<String> notFoundCodes = new ArrayList<>();
        Set<Long> addedIds = new HashSet<>();
        for (String code : readCodes(file)) {
            Optional<ICDDiagnosis> diagnosis = findByCode(code);
            if (diagnosis.isEmpty()) {
                notFoundCodes.add(code);
                continue;
            }
            if (addedIds.add(diagnosis.get().getId())) {
                diagnoses.add(new CoverageDiagnosisRefVM(
                        diagnosis.get().getId(),
                        coverageLookupService.diagnosisCode(diagnosis.get()),
                        coverageLookupService.diagnosisName(diagnosis.get())
                ));
            }
        }
        return new CoverageDiagnosisImportResultVM(diagnoses, notFoundCodes);
    }

    /** The codes of the first column, in sheet order, without blanks, duplicates or the header. */
    private List<String> readCodes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestAlertException("Select an Excel file to import.", ENTITY, "fileRequired");
        }
        Set<String> codes = new LinkedHashSet<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            for (Row row : sheet) {
                String value = formatter.formatCellValue(row.getCell(0)).trim();
                if (value.isEmpty() || TEMPLATE_HEADER.equalsIgnoreCase(value)) {
                    continue;
                }
                codes.add(value.toUpperCase(Locale.ROOT));
            }
        } catch (IOException | EncryptedDocumentException | IllegalArgumentException exception) {
            throw new BadRequestAlertException("The file is not a valid Excel file.", ENTITY, "invalidFile");
        }
        if (codes.isEmpty()) {
            throw new BadRequestAlertException("The file has no diagnosis codes.", ENTITY, "noCodes");
        }
        if (codes.size() > MAX_CODES) {
            throw new BadRequestAlertException(
                    "The file has more than " + MAX_CODES + " diagnosis codes.",
                    ENTITY,
                    "tooManyCodes"
            );
        }
        return List.copyOf(codes);
    }

    /** Exact code first; a code written without its dot (A001) also matches A00.1. */
    private Optional<ICDDiagnosis> findByCode(String code) {
        Optional<ICDDiagnosis> exact = icdDiagnosisRepository.findFirstByIcdCodeIgnoreCase(code);
        if (exact.isPresent() || code.contains(".") || code.length() <= ICD_CATEGORY_LENGTH) {
            return exact;
        }
        String dotted = code.substring(0, ICD_CATEGORY_LENGTH) + "." + code.substring(ICD_CATEGORY_LENGTH);
        return icdDiagnosisRepository.findFirstByIcdCodeIgnoreCase(dotted);
    }
}
