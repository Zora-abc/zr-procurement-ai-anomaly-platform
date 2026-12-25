package com.zr.procurement.dto;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class ImportResultDTO {
    private String batchNo;
    private int totalRows;
    private int successRows;
    private int failRows;
    private int anomalyCount;
    private int skipRows;
    private List<ImportErrorRow> errors = new ArrayList<>();
    private String errorFileName;
}
