package com.teachingassistant.delivery;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Caching rules for the web app's files, so an update shows up the next
 * time Jen opens the app. Without them browsers guess how long to keep
 * the page and the service worker, and the home-screen app can show an
 * old version for hours. Built files under /assets/ have the content hash
 * in their names, so they can be kept forever.
 */
@Component
class ClientCacheHeaders extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String path = request.getRequestURI();
		if (path.startsWith("/assets/")) {
			response.setHeader("Cache-Control", "public, max-age=31536000, immutable");
		} else if (!path.startsWith("/api/")) {
			response.setHeader("Cache-Control", "no-cache");
		}
		chain.doFilter(request, response);
	}
}
