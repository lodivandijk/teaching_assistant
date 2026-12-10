package com.teachingassistant.core;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

	List<Holiday> findByAcademicYearId(UUID academicYearId);

	/** Holidays overlapping [from, to]. */
	List<Holiday> findByStartDateLessThanEqualAndEndDateGreaterThanEqual(LocalDate to, LocalDate from);
}
