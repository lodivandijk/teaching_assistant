/**
 * Delivery — Tier 3 (sequential; needs {@code curriculum}'s {@code Lesson}
 * finalized).
 *
 * <p>Responsible for: email sending and deck rendering (HTML for the
 * viewer pane, PPTX/PDF for export). Renders from {@code Lesson}'s
 * {@code planContent}/{@code deckContent} — format export is a rendering
 * choice made from stored content, not a storage-format commitment. See
 * docs/technical-spec.md §3.
 *
 * <p>Tools this module backs: {@code email_lesson_pack},
 * {@code clone_year}. Email is on-demand only in v1 — no scheduled
 * sending. See docs/technical-spec.md §5.
 */
package com.teachingassistant.delivery;
