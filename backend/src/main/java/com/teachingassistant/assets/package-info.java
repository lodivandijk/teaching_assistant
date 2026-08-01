/**
 * Assets — Tier 2 (parallelizable once {@code core} exists).
 *
 * <p>Owns {@code Asset} (in {@code com.teachingassistant.core}). Responsible
 * for: uploads, agent-generated resources, and search (by subject/topic via
 * the linked {@code Lesson}, or free text against title/description).
 *
 * <p>Tools this module backs: {@code add_asset}, {@code generate_asset},
 * {@code search_assets}. See docs/technical-spec.md §5.
 *
 * <p>Depends only on {@code core}. The smallest, most self-contained
 * domain module.
 */
package com.teachingassistant.assets;
