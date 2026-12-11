package com.teachingassistant.agent;

/** The short status line Jen sees while a tool runs, e.g. "Saving the lesson…". */
final class ToolStatusLabels {

	private ToolStatusLabels() {}

	static String forTool(String toolName) {
		if (toolName.startsWith("render_") || toolName.startsWith("list_")) {
			return "Getting that ready to show you…";
		}
		if (toolName.startsWith("get_") || toolName.startsWith("query_") || toolName.startsWith("find_")) {
			return "Checking your plans…";
		}
		if (toolName.contains("slot") || toolName.contains("timetable") || toolName.contains("holiday")
				|| toolName.contains("schedule") || toolName.contains("calendar") || toolName.contains("event")) {
			return "Updating the calendar…";
		}
		if (toolName.contains("deck")) {
			return "Building the slides…";
		}
		return "Saving your plans…";
	}
}
