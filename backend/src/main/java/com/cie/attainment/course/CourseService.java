package com.cie.attainment.course;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import com.cie.attainment.institution.DepartmentRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course-catalogue setup.
 *
 * <p>Creating a course needs institution-wide permission, and the supplier department must belong to
 * the caller's institution. Reading the catalogue needs only an authenticated {@code course:read}
 * grant; course-scoped data is protected by the more specific permissions later.</p>
 */
@Service
public class CourseService {

    static final String ENTITY = "courses";

    private final CourseRepository courses;
    private final DepartmentRepository departments;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public CourseService(
            CourseRepository courses,
            DepartmentRepository departments,
            AuthorizationService authorization,
            AuditService audit) {
        this.courses = courses;
        this.departments = departments;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Course> list(UUID departmentId, Pageable pageable) {
        authorization.require(Permission.COURSE_READ);
        UUID institutionId = authorization.currentInstitutionId();
        if (departmentId != null) {
            departments.findById(institutionId, departmentId)
                    .orElseThrow(() -> new NotFoundException("Department", departmentId));
        }
        return courses.findPage(institutionId, departmentId, pageable);
    }

    @Transactional(readOnly = true)
    public Course get(UUID courseId) {
        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireAnyCourseRead(course.id(), course.departmentId());
        return course;
    }

    @Transactional
    public Course create(
            UUID departmentId,
            String code,
            String title,
            BigDecimal credits,
            String courseType,
            Integer expectedCoCount) {

        authorization.requireInstitution(Permission.COURSE_CREATE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        if (departmentId == null) {
            throw new ValidationException("departmentId", "departmentId is required.");
        }
        String normalizedCode = TextNormalizer.code(code, "code");
        String normalizedTitle = normalizeTitle(title);
        validateCredits(credits);
        validateExpectedCoCount(expectedCoCount);
        String normalizedType = normalizeOptional(courseType, "courseType");

        departments.findById(institutionId, departmentId)
                .orElseThrow(() -> new NotFoundException("Department", departmentId));

        if (courses.existsByCode(departmentId, normalizedCode)) {
            throw new ConflictException("Course code already exists in this department.");
        }

        Course course = new Course(
                UUID.randomUUID(),
                departmentId,
                normalizedCode,
                normalizedTitle,
                credits,
                normalizedType,
                expectedCoCount,
                null,
                null);
        try {
            courses.insert(course, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("Course code already exists in this department.");
        }

        Course saved = courses.findById(institutionId, course.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted course could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public Course update(
            UUID courseId,
            String title,
            BigDecimal credits,
            String courseType,
            Integer expectedCoCount) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course existing = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.COURSE_UPDATE, existing.id(), existing.departmentId());

        if (title == null && credits == null && courseType == null && expectedCoCount == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        String updatedTitle = title == null ? existing.title() : normalizeTitle(title);
        BigDecimal updatedCredits = credits == null ? existing.credits() : validateCredits(credits);
        String updatedType = courseType == null
                ? existing.courseType()
                : normalizeOptional(courseType, "courseType");
        Integer updatedExpectedCoCount = expectedCoCount == null
                ? existing.expectedCoCount()
                : validateExpectedCoCount(expectedCoCount);

        Course updated = new Course(
                existing.id(),
                existing.departmentId(),
                existing.code(),
                updatedTitle,
                updatedCredits,
                updatedType,
                updatedExpectedCoCount,
                existing.createdAt(),
                existing.updatedAt());
        courses.update(updated, actorId);

        Course saved = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new IllegalStateException(
                        "An updated course could not be read back"));
        audit.recordUpdate(ENTITY, saved.id(), snapshot(existing), snapshot(saved), null);
        return saved;
    }

    private static String normalizeTitle(String title) {
        String normalized = TextNormalizer.required(title, "title");
        if (normalized.length() > 200) {
            throw new ValidationException("title", "title must be at most 200 characters.");
        }
        return normalized;
    }

    private static BigDecimal validateCredits(BigDecimal credits) {
        if (credits == null || credits.signum() < 0
                || credits.compareTo(new BigDecimal("99.99")) > 0) {
            throw new ValidationException(
                    "credits", "credits must be between 0.00 and 99.99.");
        }
        return credits;
    }

    private static Integer validateExpectedCoCount(Integer expectedCoCount) {
        if (expectedCoCount != null && (expectedCoCount < 1 || expectedCoCount > 20)) {
            throw new ValidationException(
                    "expectedCoCount", "expectedCoCount must be between 1 and 20.");
        }
        return expectedCoCount;
    }

    private static String normalizeOptional(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() > 40) {
            throw new ValidationException(field, field + " must be at most 40 characters.");
        }
        return trimmed;
    }

    private static Map<String, Object> snapshot(Course course) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", course.id());
        values.put("departmentId", course.departmentId());
        values.put("code", course.code());
        values.put("title", course.title());
        values.put("credits", course.credits());
        values.put("courseType", course.courseType());
        values.put("expectedCoCount", course.expectedCoCount());
        return values;
    }
}
