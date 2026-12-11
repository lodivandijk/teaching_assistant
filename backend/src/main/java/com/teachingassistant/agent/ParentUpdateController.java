package com.teachingassistant.agent;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The sidebar switch for the Sunday parent update ({@link WeeklyParentUpdate}). */
@RestController
@RequiredArgsConstructor
public class ParentUpdateController {

	private final WeeklyParentUpdate weeklyParentUpdate;

	public record Setting(boolean enabled) {}

	@GetMapping("/api/parent-update")
	public Setting get() {
		return new Setting(weeklyParentUpdate.isEnabled());
	}

	@PutMapping("/api/parent-update")
	public Setting set(@RequestBody Setting setting) {
		weeklyParentUpdate.setEnabled(setting.enabled());
		return get();
	}
}
