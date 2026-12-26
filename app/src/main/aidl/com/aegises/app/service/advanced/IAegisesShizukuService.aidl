package com.aegises.app.service.advanced;

interface IAegisesShizukuService {
    void destroy() = 16777114;
    String readCpuInfoSummary() = 1;
    String readSensitiveAppOpsSummary() = 2;
}
