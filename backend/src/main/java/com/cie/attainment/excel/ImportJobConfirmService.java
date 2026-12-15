package com.cie.attainment.excel;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.jobs.ImportJobType;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resolves an import job and delegates to the type-specific confirm service. */
@Service
public class ImportJobConfirmService {

    private final ImportJobRepository importJobs;
    private final RosterImportService rosterImport;
    private final MarksImportService marksImport;
    private final AuthorizationService authorization;

    public ImportJobConfirmService(
            ImportJobRepository importJobs,
            RosterImportService rosterImport,
            MarksImportService marksImport,
            AuthorizationService authorization) {
        this.importJobs = importJobs;
        this.rosterImport = rosterImport;
        this.marksImport = marksImport;
        this.authorization = authorization;
    }

    @Transactional
    public Object confirm(UUID jobId) {
        UUID institutionId = authorization.currentInstitutionId();
        ImportJob job = importJobs.findById(institutionId, jobId)
                .orElseThrow(() -> new NotFoundException("ImportJob", jobId));

        if (job.importType() == ImportJobType.ROSTER) {
            return rosterImport.confirmImport(jobId);
        }
        if (job.importType() == ImportJobType.CIE_MARKS) {
            return marksImport.confirmImport(jobId);
        }
        throw new ValidationException(
                "jobId", "Unsupported import job type for confirm: " + job.importType());
    }
}
