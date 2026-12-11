package com.example.carrental.web;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

/** Talks to the running application over real HTTP. */
public final class ApiClient {

	private final HttpClient http = HttpClient.newHttpClient();
	private final URI baseUrl;

	public ApiClient(int port) {
		this.baseUrl = URI.create("http://localhost:" + port);
	}

	public HttpResponse<String> get(String path) {
		return send(HttpRequest.newBuilder(baseUrl.resolve(path)).GET());
	}

	public HttpResponse<String> post(String path, String json) {
		return post(path, json, "*/*");
	}

	public HttpResponse<String> post(String path, String json, String accept) {
		return send(HttpRequest.newBuilder(baseUrl.resolve(path))
				.header("Content-Type", "application/json")
				.header("Accept", accept)
				.POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)));
	}

	public HttpResponse<String> trace(String path) {
		return send(HttpRequest.newBuilder(baseUrl.resolve(path))
				.method("TRACE", HttpRequest.BodyPublishers.noBody()));
	}

	private HttpResponse<String> send(HttpRequest.Builder request) {
		try {
			return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
		catch (IOException exception) {
			throw new IllegalStateException("The request did not get through", exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while waiting for a response", exception);
		}
	}
}
