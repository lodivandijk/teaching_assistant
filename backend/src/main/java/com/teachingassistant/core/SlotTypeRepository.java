package com.teachingassistant.core;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlotTypeRepository extends JpaRepository<SlotType, UUID> {

	Optional<SlotType> findByNameIgnoreCase(String name);

	List<SlotType> findAllByOrderByCategoryAscNameAsc();
}
