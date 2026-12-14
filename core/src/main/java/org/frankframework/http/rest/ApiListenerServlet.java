/*
   Copyright 2017-2026 WeAreFrank!

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
package org.frankframework.http.rest;

import java.io.IOException;
import java.io.Serial;
import java.security.GeneralSecurityException;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonWriter;
import jakarta.json.JsonWriterFactory;
import jakarta.json.stream.JsonGenerator;
import jakarta.mail.MessagingException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.text.StringEscapeUtils;
import org.apache.http.HttpEntity;
import org.apache.logging.log4j.CloseableThreadContext;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.ThreadContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.util.InvalidMimeTypeException;
import org.springframework.util.MimeType;

import com.nimbusds.jose.util.JSONObjectUtils;

import org.frankframework.core.PipeLineSession;
import org.frankframework.core.SpringSecurityHandler;
import org.frankframework.http.AbstractHttpServlet;
import org.frankframework.http.HttpHeaderUtils;
import org.frankframework.http.HttpStatusResolver;
import org.frankframework.http.mime.MultipartUtils;
import org.frankframework.http.mime.MultipartUtils.MultipartMessages;
import org.frankframework.jwt.AuthorizationException;
import org.frankframework.jwt.JwtSecurityHandler;
import org.frankframework.lifecycle.IbisInitializer;
import org.frankframework.lifecycle.servlets.URLRequestMatcher;
import org.frankframework.management.bus.BusMessageUtils;
import org.frankframework.stream.Message;
import org.frankframework.stream.MessageContext;
import org.frankframework.util.AppConstants;
import org.frankframework.util.CookieUtil;
import org.frankframework.util.DateFormatUtils;
import org.frankframework.util.EnumUtils;
import org.frankframework.util.HttpUtils;
import org.frankframework.util.LogUtil;
import org.frankframework.util.MessageUtils;
import org.frankframework.util.StreamUtil;
import org.frankframework.util.StringUtil;
import org.frankframework.util.TimeProvider;
import org.frankframework.util.XmlBuilder;

/**
 *
 * @author Niels Meijer
 *
 */
@IbisInitializer
public class ApiListenerServlet extends AbstractHttpServlet {
	private static final Logger LOG = LogUtil.getLogger(ApiListenerServlet.class);
	@Serial private static final long serialVersionUID = 1L;

	public static final String AUTHENTICATION_COOKIE_NAME = "authenticationToken";
	public static final String UPDATE_ETAG_CONTEXT_KEY = "updateEtag";

	private static final List<String> IGNORE_HEADERS = List.of("connection", "transfer-encoding", "content-type", "authorization");

	private final int authTTL = AppConstants.getInstance().getInt("api.auth.token-ttl", 60 * 60 * 24 * 7); // Defaults to 7 days
	private final String corsAllowOrigin = AppConstants.getInstance().getString("api.auth.cors.allowOrigin", "*"); // Defaults to everything
	private final String corsExposeHeaders = AppConstants.getInstance().getString("api.auth.cors.exposeHeaders", "Allow, ETag, Content-Disposition");

	private transient ApiServiceDispatcher dispatcher = null;
	private transient IApiCache cache = null;

	@Override
	public void init() throws ServletException {
		if (dispatcher == null) {
			dispatcher = ApiServiceDispatcher.getInstance();
		}
		if (cache == null) {
			cache = ApiCacheManager.getInstance();
		}

		super.init();
	}

	@Override
	public void destroy() {
		if(dispatcher != null) {
			dispatcher.clear();
		}

		super.destroy();
	}

	public void returnJson(HttpServletResponse response, JsonObject json) throws IOException {
		response.setStatus(HttpStatus.OK.value());

		Map<String, Boolean> config = new HashMap<>();
		config.put(JsonGenerator.PRETTY_PRINTING, true);
		JsonWriterFactory factory = Json.createWriterFactory(config);
		response.setHeader("Content-Type", "application/json");
		try (JsonWriter jsonWriter = factory.createWriter(response.getOutputStream(), StreamUtil.DEFAULT_CHARSET)) {
			jsonWriter.write(json);
		}
	}

	private static String createEndpointUrlFromRequest(HttpServletRequest request) {
		String requestUrl = request.getRequestURL().toString(); // raw request -> schema+hostname+port/context-path/servlet-path/+request-uri
		requestUrl = HttpUtils.urlDecode(requestUrl);
		String requestPath = request.getPathInfo(); // -> the remaining path, starts with a /. Is automatically decoded by the web container!
		return requestUrl.substring(0, requestUrl.indexOf(requestPath));
	}

	@Override
	protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {

		final String remoteUser = BusMessageUtils.getUserPrincipalName();

		final ApiListener.HttpMethod method;
		try {
			method = EnumUtils.parse(ApiListener.HttpMethod.class, request.getMethod());
		} catch (IllegalArgumentException e) {
			response.setStatus(HttpStatus.METHOD_NOT_ALLOWED.value());
			LOG.warn("{} method [{}] not allowed", () -> createAbortMessage(remoteUser, HttpStatus.METHOD_NOT_ALLOWED.value()), request::getMethod);
			return;
		}

		String uri = request.getPathInfo();
		LOG.info("ApiListenerServlet dispatching uri [{}] and method [{}]{}",
				uri, method, (StringUtils.isNotEmpty(remoteUser) ? " issued by ["+ remoteUser +"]" : ""));

		if (uri == null) {
			response.setStatus(HttpStatus.BAD_REQUEST.value());
			LOG.warn("{} empty uri", () -> createAbortMessage(remoteUser, HttpStatus.BAD_REQUEST.value()));
			return;
		}
		if(uri.endsWith("/")) {
			uri = uri.substring(0, uri.length()-1);
		}

		try {
			/*
			 * Generate OpenApi specification
			 */
			if("/openapi.json".equalsIgnoreCase(uri)) {
				generateOpenApiSpec(request, response);
				return;
			}

			/*
			 * Generate an OpenApi json file for a set of ApiDispatchConfigs
			 * @Deprecated This is here to support old URLs
			 */
			if(uri.endsWith("openapi.json")) {
				generatePartialOpenApiSpec(uri, request, response);
				return;
			}

			handleRequest(request, response, method, uri);
		} finally {
			ThreadContext.clearAll();
		}
	}

	private void generatePartialOpenApiSpec(String uri, HttpServletRequest request, HttpServletResponse response) throws IOException {
		String endpoint = createEndpointUrlFromRequest(request);
		final String cleanedUri = uri.substring(0, uri.lastIndexOf("/"));
		ApiDispatchConfig apiConfig = dispatcher.findExactMatchingConfigForUri(cleanedUri);
		if (apiConfig == null) {
			response.sendError(HttpStatus.NOT_FOUND.value(), "OpenApi specification not found");
			return;
		}
		JsonObject jsonSchema = dispatcher.generateOpenApiJsonSchema(apiConfig, endpoint);
		returnJson(response, jsonSchema);
	}

	private void generateOpenApiSpec(HttpServletRequest request, HttpServletResponse response) throws IOException {
		String endpoint = createEndpointUrlFromRequest(request);
		String specUri = request.getParameter("uri");
		JsonObject jsonSchema;
		if(specUri != null) {
			ApiDispatchConfig apiConfig = dispatcher.findExactMatchingConfigForUri(specUri);
			if(apiConfig != null) {
				jsonSchema = dispatcher.generateOpenApiJsonSchema(apiConfig, endpoint);
			} else {
				jsonSchema = null;
			}
		} else {
			jsonSchema = dispatcher.generateOpenApiJsonSchema(endpoint);
		}
		if (jsonSchema == null) {
			response.sendError(HttpStatus.NOT_FOUND.value(), "OpenApi specification not found");
			return;
		}
		returnJson(response, jsonSchema);
	}

	private void handleRequest(HttpServletRequest request, HttpServletResponse response, ApiListener.HttpMethod method, String uri) {
		String remoteUser = request.getRemoteUser();

		ApiDispatchConfig config = dispatcher.findConfigForRequest(method, uri);
		if (config == null) {
			LOG.warn("{} no ApiListener configured for [{}]", ()-> createAbortMessage(remoteUser, HttpStatus.NOT_FOUND.value()), ()-> uri);
			response.setStatus(HttpStatus.NOT_FOUND.value());
			return;
		}

		/*
		 * Handle Cross-Origin Resource Sharing
		 * TODO make this work behind loadbalancers/reverse proxies
		 * TODO check if request ip/origin header matches allowOrigin property
		 */
		if (handleCorsPreflightRequest(request, response, method, config)) return;

		/*
		 * Get serviceClient
		 */
		ApiListener listener = config.getApiListener(method);
		if (listener == null) {
			LOG.warn("{} method [{}] not found", () -> createAbortMessage(remoteUser, HttpStatus.METHOD_NOT_ALLOWED.value()), ()-> method);
			response.setStatus(HttpStatus.METHOD_NOT_ALLOWED.value());
			return;
		}

		LOG.trace("ApiListenerServlet calling service [{}]", listener::getName);

		/*
		 * Initiate and populate messageContext
		 */

		try (final CloseableThreadContext.Instance ignored = CloseableThreadContext.put(LogUtil.MDC_LISTENER_KEY, listener.getName());
			final PipeLineSession pipelineSession = new PipeLineSession()) {

			pipelineSession.put(PipeLineSession.HTTP_METHOD_KEY, method);
			pipelineSession.put(PipeLineSession.HTTP_REQUEST_KEY, request);
			pipelineSession.put(PipeLineSession.HTTP_RESPONSE_KEY, response);
			pipelineSession.setSecurityHandler(new SpringSecurityHandler());

			try {
				/*
				 * An HMAC signature covers the raw request body, so only for that authentication method
				 * the body is read here, before the request is authenticated.
				 *
				 * Every other method reads the body further down, after authentication, on purpose:
				 * - a multipart request would otherwise be parsed, and its parts put in the PipeLineSession,
				 *   on behalf of a caller that has not been authenticated yet.
				 * - the request parameters are extracted before the body is read. Reading the body first
				 *   changes which parameters are available and which value wins when a multipart field
				 *   and a query parameter share a name.
				 */
				Message body = null;
				if (listener.getAuthenticationMethod() == ApiListener.AuthenticationMethods.HMAC) {
					if (MultipartUtils.isMultipart(request)) {
						LOG.warn("{} HMAC authentication is not supported for multipart requests", () -> createAbortMessage(remoteUser, HttpStatus.BAD_REQUEST.value()));
						response.sendError(HttpStatus.BAD_REQUEST.value(), "HMAC authentication is not supported for multipart requests");
						return;
					}
					body = parseMessageFromRequest(request, response, listener, pipelineSession, remoteUser);
					if (body == null) return; // Error reading request
				}

				/*
				 * Check authentication
				 */
				ApiPrincipal userPrincipal;

				if (listener.getAuthenticationMethod() != ApiListener.AuthenticationMethods.NONE) {
					userPrincipal = checkAuthorization(request, response, listener, pipelineSession, body);
					if (userPrincipal == null) {
						return;
					}
				} else {
					userPrincipal = null;
				}

				// Remove this? it's now available as header value
				pipelineSession.put("remoteAddr", request.getRemoteAddr());
				if (userPrincipal != null)
					pipelineSession.put(PipeLineSession.API_PRINCIPAL_KEY, userPrincipal);
				pipelineSession.put("uri", uri);

				/*
				 * Evaluate preconditions
				 */
				final String acceptHeader = request.getHeader("Accept");
				if (!listener.accepts(acceptHeader)) { // If an Accept header is present, make sure we comply to it!
					LOG.warn("{} client expects Accept [{}] but listener can only provide [{}]", () -> createAbortMessage(request.getRemoteUser(), HttpStatus.NOT_ACCEPTABLE.value()), ()-> acceptHeader, listener::getContentType);
					response.sendError(HttpStatus.NOT_ACCEPTABLE.value(), "endpoint cannot provide the supplied MimeType");
					return;
				}

				if (!listener.isConsumable(request.getContentType())) {
					LOG.warn("{} did not match consumes [{}] got [{}] instead", ()-> createAbortMessage(remoteUser, HttpStatus.UNSUPPORTED_MEDIA_TYPE.value()), listener::getConsumes, request::getContentType);
					response.setStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value());
					return;
				}

				String etagCacheKey = isEtagCacheMatch(request, response, method, uri, listener, remoteUser);
				if (etagCacheKey == null) return;
				pipelineSession.put(UPDATE_ETAG_CONTEXT_KEY, listener.isUpdateEtag());

				/*
				 * Check authorization
				 */
				// TODO: authentication implementation

				/*
				 * Map uriIdentifiers into PipeLineSession
				 */
				mapUriIdentifiersToSession(uri, listener, pipelineSession);

				/*
				 * Map queryParameters into messageContext
				 */
				Map<String, Object> httpParams = extractRequestParams(request, listener);
				pipelineSession.putAll(httpParams); // This is for legacy support
				pipelineSession.put("HttpParameters", httpParams);

				/*
				 * Map headers into messageContext
				 */
				if (StringUtils.isNotEmpty(listener.getHeaderParams())) {
					pipelineSession.put("headers", extractHeaderParamsAsXml(request, listener));
				}

				/*
				 * Read the request body, unless that was already done to verify an HMAC signature (see above).
				 * If applicable, map multipart parts into the PipeLineSession.
				 */
				if (body == null) {
					body = parseMessageFromRequest(request, response, listener, pipelineSession, remoteUser);
					if (body == null) return; // Error reading request
				}

				pipelineSession.put("HttpHeaders", body.getContext().get("Header"));
				/*
				 * Compile Allow header
				 */
				pipelineSession.put("allowedMethods", buildAllowedMethodsHeader(config.getMethods()));

				final String messageId = getHeaderOrDefault(request, listener.getMessageIdHeader(), () -> MessageUtils.generateMessageId("HTTP[" + listener.getName() + "]"));
				final String correlationId = getHeaderOrDefault(request, listener.getCorrelationIdHeader(), () -> messageId);
				PipeLineSession.updateListenerParameters(pipelineSession, messageId, correlationId);

				/*
				 * Do the actual request processing by the ApiListener.
				 * Body may not be null!
				 */
				Message result = listener.processRequest(body, pipelineSession);

				/*
				 * Calculate an eTag over the processed result and store in cache
				 */
				if (Boolean.TRUE.equals(pipelineSession.getBoolean(UPDATE_ETAG_CONTEXT_KEY))) {
					calculateEtags(response, method, uri, listener, result, etagCacheKey);
				}

				/*
				 * If a Last Modified value is present, set the 'Last-Modified' header.
				 */
				long lastModDate = TimeProvider.now().toEpochMilli();
				if(Message.isNotEmpty(result)) {
					String lastModified = result.getContext().get(MessageContext.METADATA_MODIFICATIONTIME);
					if(StringUtils.isNotEmpty(lastModified)) {
						lastModDate = DateFormatUtils.parseToInstant(lastModified, DateFormatUtils.FULL_GENERIC_FORMATTER).toEpochMilli();
					}
				}
				response.setDateHeader("Last-Modified", lastModDate);
				// If no eTag header is present, disable browser caching. Else force browser to revalidate the request.
				StringBuilder cacheControl = new StringBuilder();
				if(!response.containsHeader("etag")) {
					cacheControl.append("no-store, no-cache, ");
					response.setHeader("Pragma", "no-cache");
					LOG.trace("disabling cache for uri [{}]", request::getRequestURI);
				}
				cacheControl.append("must-revalidate, max-age=0, post-check=0, pre-check=0");
				response.setHeader("Cache-Control", cacheControl.toString());

				/*
				 * Add headers
				 */
				response.addHeader("Allow", (String) pipelineSession.get("allowedMethods"));

				if (Message.isNotEmpty(result) || method == ApiListener.HttpMethod.HEAD) {
					MimeType contentType = determineContentType(pipelineSession, listener, result);
					result.getContext().withMimeType(contentType);
					response.setContentType(contentType.toString());
					if (result.size() != Message.MESSAGE_SIZE_UNKNOWN) {
						response.setContentLengthLong(result.size());
					}
				}

				if (StringUtils.isNotEmpty(listener.getContentDispositionHeaderSessionKey())) {
					String contentDisposition = pipelineSession.getString(listener.getContentDispositionHeaderSessionKey());

					if (StringUtils.isNotEmpty(contentDisposition)) {
						HttpHeaderUtils.checkContentDispositionValueForValidFilename(contentDisposition);

						LOG.debug("Setting Content-Disposition header to [{}]", contentDisposition);
						response.setHeader("Content-Disposition", contentDisposition);
					}
				}

				/*
				 * Check if an 'exitcode' has been defined or if a status-code has been added to the messageContext.
				 * Should always be a valid HTTP status code.
				 */
				int statusCode = pipelineSession.get(PipeLineSession.EXIT_CODE_CONTEXT_KEY, 200);
				response.setStatus(HttpStatusResolver.validateHttpStatusCode(statusCode));

				if (method != ApiListener.HttpMethod.HEAD) {
					/*
					 * Finalize the pipeline and write the result to the response
					 */
					final boolean outputWritten = writeToResponseStream(listener, response, result, pipelineSession);
					if (!outputWritten) {
						LOG.debug("No output written, set content-type header to null");
						response.resetBuffer();
						response.setContentType(null);
					}
				}
				LOG.trace("ApiListenerServlet finished with statusCode [{}] result [{}]", statusCode, result);
			} catch (Exception e) {
				LOG.warn("ApiListenerServlet caught exception, will rethrow as ServletException", e);
				try {
					response.reset();
					response.sendError(HttpStatus.INTERNAL_SERVER_ERROR.value(), e.getMessage());

				} catch (IOException | IllegalStateException ex) {
					LOG.warn("an error occurred while trying to handle exception [{}]", e.getMessage(), ex);
					// We're only informing the end user(s), no need to catch this error...
					response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
				}
			}
		}
	}

	private boolean handleCorsPreflightRequest(HttpServletRequest request, HttpServletResponse response, ApiListener.HttpMethod method, ApiDispatchConfig config) {
		String origin = request.getHeader("Origin");
		if (method == ApiListener.HttpMethod.OPTIONS || origin != null) {
			response.setHeader("Access-Control-Allow-Origin", corsAllowOrigin);
			String headers = request.getHeader("Access-Control-Request-Headers");
			if (headers != null) {
				// Strip CR & LF characters from the headers as they come from request and Codacy warns
				// this could result in a security issue.
				response.setHeader("Access-Control-Allow-Headers", StringEscapeUtils.escapeJava(headers));
			}
			response.setHeader("Access-Control-Expose-Headers", corsExposeHeaders);

			String methods = config.getMethods().stream()
					.map(ApiListener.HttpMethod::name)
					.collect(Collectors.joining(", "));
			response.setHeader("Access-Control-Allow-Methods", methods);

			// Only cut off OPTIONS (aka preflight) requests
			if (method == ApiListener.HttpMethod.OPTIONS) {
				response.setStatus(HttpStatus.OK.value());
				LOG.trace("Aborting preflight request with status [200], method [{}]", method);
				return true;
			}
		}
		return false;
	}

	private @Nullable ApiPrincipal checkAuthorization(HttpServletRequest request, HttpServletResponse response, ApiListener listener, PipeLineSession pipelineSession, @Nullable Message body) throws IOException {
		String authorizationToken = null;
		Cookie authorizationCookie = null;
		ApiPrincipal userPrincipal = null;

		switch (listener.getAuthenticationMethod()) {
			case COOKIE:
				authorizationCookie = CookieUtil.getCookie(request, AUTHENTICATION_COOKIE_NAME);
				if(authorizationCookie != null) {
					authorizationToken = authorizationCookie.getValue();
					authorizationCookie.setPath("/");
				}
				break;
			case HEADER:
				authorizationToken = request.getHeader(HttpHeaders.AUTHORIZATION);
				break;
			case AUTHROLE:
				List<String> roles = listener.getAuthenticationRoleList();
				if (roles != null) {
					boolean userIsInRole = roles.stream().anyMatch(request::isUserInRole);
					if (userIsInRole) {
						userPrincipal = new ApiPrincipal();
					}
				}
				break;
			case JWT:
				String authorizationHeader = request.getHeader(listener.getJwtHeader());
				boolean isNonStandardJwtAuthHeader = !HttpHeaders.AUTHORIZATION.equalsIgnoreCase(listener.getJwtHeader());
				if (StringUtils.isNotEmpty(authorizationHeader) && (authorizationHeader.startsWith("Bearer") || isNonStandardJwtAuthHeader)) {
					try {
						String jwtToken = Strings.CI.removeStart(authorizationHeader, "Bearer ");
						Map<String, Object> claimsSet = listener.getJwtValidator().validateJWT(jwtToken);
						pipelineSession.setSecurityHandler(new JwtSecurityHandler(claimsSet, listener.getRoleClaim(), listener.getPrincipalNameClaim()));
						pipelineSession.put("ClaimsSet", JSONObjectUtils.toJSONString(claimsSet));
					} catch (Exception e) {
						LOG.warn("unable to validate jwt",e);
						response.sendError(HttpStatus.UNAUTHORIZED.value(), e.getMessage());
						return null;
					}
				} else {
					response.sendError(HttpStatus.UNAUTHORIZED.value(), "JWT is not provided as bearer token");
					return null;
				}
				String requiredClaims = listener.getRequiredClaims();
				String exactMatchClaims = listener.getExactMatchClaims();
				String anyMatchClaims = listener.getAnyMatchClaims();
				JwtSecurityHandler handler = (JwtSecurityHandler)pipelineSession.getSecurityHandler();
				try {
					handler.validateClaims(requiredClaims, exactMatchClaims, anyMatchClaims);
					if (StringUtils.isNotEmpty(listener.getRoleClaim())) {
						List<String> authRoles = listener.getAuthenticationRoleList();
						if (authRoles != null) {
							boolean userIsInRole = authRoles.stream().anyMatch(handler::isUserInRole);
							if (userIsInRole) {
								userPrincipal = new ApiPrincipal();
							}
						} else {
							userPrincipal = new ApiPrincipal();
						}
					} else {
						userPrincipal = new ApiPrincipal();
					}
				} catch (AuthorizationException e) {
					response.sendError(HttpStatus.FORBIDDEN.value(), e.getMessage());
					return null;
				}

				break;
			case HMAC:
				try {
					if (body == null) {
						// The caller reads the body before authenticating an HMAC request, see service(..)
						throw new IllegalArgumentException("the request body is required to verify an HMAC signature");
					}
					byte[] rawBody = body.asByteArray();
					if (listener.getHmacVerifier().verify(rawBody, request.getHeader(listener.getHmacHeader()))) {
						userPrincipal = new ApiPrincipal();
					} else {
						LOG.warn("{} HMAC signature in header [{}] did not match", () -> createAbortMessage(request.getRemoteUser(), HttpStatus.UNAUTHORIZED.value()), listener::getHmacHeader);
						response.sendError(HttpStatus.UNAUTHORIZED.value(), "invalid signature");
						return null;
					}
				} catch (GeneralSecurityException e) {
					LOG.warn("unable to verify HMAC signature", e);
					response.sendError(HttpStatus.UNAUTHORIZED.value(), "unable to verify signature");
					return null;
				}
				break;
			default:
				break;
		}

		if (authorizationToken != null && cache.containsKey(authorizationToken))
			userPrincipal = (ApiPrincipal) cache.get(authorizationToken);

		if (userPrincipal == null || !userPrincipal.isLoggedIn()) {
			cache.remove(authorizationToken);
			if(authorizationCookie != null) {
				CookieUtil.addCookie(request, response, authorizationCookie, 0);
			}

			response.setStatus(HttpStatus.UNAUTHORIZED.value());
			LOG.warn("{} no (valid) credentials supplied", () -> createAbortMessage(request.getRemoteUser(), HttpStatus.UNAUTHORIZED.value()));
			return null;
		}

		if (authorizationCookie != null) {
			CookieUtil.addCookie(request, response, authorizationCookie, authTTL);
		}

		if (authorizationToken != null) {
			userPrincipal.updateExpiry();
			userPrincipal.setToken(authorizationToken);
			cache.put(authorizationToken, userPrincipal, authTTL);
			pipelineSession.put("authorizationToken", authorizationToken);
		}

		return userPrincipal;
	}

	/**
	 * Check of there is a match on ETAG header and cached version.
	 * The method returns an ETAG value, or {@code null} if there was a match and processing can be skipped.
	 */
	private @Nullable String isEtagCacheMatch(HttpServletRequest request, HttpServletResponse response, ApiListener.HttpMethod method, String uri, ApiListener listener, String remoteUser) {
		String etagCacheKey = ApiCacheManager.buildCacheKey(uri);
		LOG.debug("Evaluating preconditions for listener[{}] etagKey[{}]", listener.getName(), etagCacheKey);
		if (cache.containsKey(etagCacheKey)) {
			String cachedEtag = (String) cache.get(etagCacheKey);
			LOG.debug("found etag value[{}] for key[{}]", cachedEtag, etagCacheKey);

			if (method == ApiListener.HttpMethod.GET) {
				String ifNoneMatch = request.getHeader("If-None-Match");
				if (ifNoneMatch != null && ifNoneMatch.equals(cachedEtag)) {
					response.setStatus(HttpStatus.NOT_MODIFIED.value());
					if (LOG.isDebugEnabled()) LOG.debug("{} matched if-none-match [{}]", () -> createAbortMessage(remoteUser, HttpStatus.NOT_MODIFIED.value()), ()->ifNoneMatch);
					return null;
				}
			}
			else {
				String ifMatch = request.getHeader("If-Match");
				if (ifMatch != null && !ifMatch.equals(cachedEtag)) {
					response.setStatus(HttpStatus.PRECONDITION_FAILED.value());
					LOG.warn("{} matched if-match [{}] method [{}]", () -> createAbortMessage(remoteUser, HttpStatus.PRECONDITION_FAILED.value()), ()->ifMatch, ()-> method);
					return null;
				}
			}
		}
		return etagCacheKey;
	}

	private static void mapUriIdentifiersToSession(String uri, ApiListener listener, PipeLineSession pipelineSession) {
		String[] patternSegments = listener.getUriPattern().split("/");
		String[] uriSegments = uri.split("/");
		int uriIdentifier = 0;
		for (int i = 0; i < patternSegments.length; i++) {
			final String segment = patternSegments[i];
			final String name;

			if("*".equals(segment)) {
				name = "uriIdentifier_"+uriIdentifier;
			} else if(segment.startsWith("{") && segment.endsWith("}")) {
				name = segment.substring(1, segment.length()-1);
			} else {
				name = null;
			}

			if (name != null) {
				uriIdentifier++;
				if (LOG.isTraceEnabled()) LOG.trace("setting uriSegment [{}] to [{}]", name, uriSegments[i]);
				pipelineSession.put(name, uriSegments[i]);
			}
		}
	}

	private void calculateEtags(HttpServletResponse response, ApiListener.HttpMethod method, String uri, ApiListener listener, Message result, String etagCacheKey) {
		LOG.debug("calculating etags over processed result");
		String cleanPattern = listener.getCleanPattern();
		if (Message.isNotEmpty(result) && method == ApiListener.HttpMethod.GET && cleanPattern != null) { // If the data has changed, generate a new eTag
			String eTag = MessageUtils.generateMD5Hash(result);
			if(eTag != null) {
				LOG.debug("adding/overwriting etag with key[{}] value[{}]", etagCacheKey, eTag);
				cache.put(etagCacheKey, eTag);
				response.addHeader("etag", eTag);
			} else {
				LOG.debug("skipping etag with key[{}] computed value is null", etagCacheKey);
			}
		}
		else {
			LOG.debug("removing etag with key[{}]", etagCacheKey);
			cache.remove(etagCacheKey);

			// Not only remove the eTag for the selected resources but also the collection
			String key = ApiCacheManager.getParentCacheKey(listener, uri, method);
			if(key != null) {
				LOG.debug("removing parent etag with key[{}]", key);
				cache.remove(key);
			}
		}
	}

	/**
	 * Parse the request into a Message. Returns {@code null} if there was an error.
	 */
	private @Nullable Message parseMessageFromRequest(HttpServletRequest request, HttpServletResponse response, ApiListener listener, PipeLineSession pipelineSession, String remoteUser) throws IOException {
		// TODO fix HttpSender#handleMultipartResponse(..)
		if (!MultipartUtils.isMultipart(request)) {
			try {
				return MessageUtils.parseContentAsMessage(request);
			} catch (IOException e) {
				LOG.warn(() -> "%s Could not read request: %s".formatted(createAbortMessage(remoteUser, HttpStatus.BAD_REQUEST.value()), e.getMessage()), e);
				response.sendError(HttpStatus.BAD_REQUEST.value(), "Could not read request");
				return null;
			}
		}

		final Message body;
		final String multipartBodyName = listener.getMultipartBodyName();
		try {
			MultipartMessages parts = MultipartUtils.parseMultipart(request.getInputStream(), request.getContentType(), multipartBodyName);
			body = parts.body();
			for (Entry<String, Message> entry : parts.messages().entrySet()) {
				String fieldName = entry.getKey();
				if (!listener.isParameterAllowed(fieldName)) {
					LOG.warn("Request contains multipart field [{}] which is not allowed", fieldName);
					continue;
				}
				pipelineSession.put(fieldName, entry.getValue());
			}
			pipelineSession.put(MultipartUtils.MULTIPART_ATTACHMENTS_SESSION_KEY, parts.multipartXml());
		} catch (IOException | MessagingException e) {
			LOG.warn(() -> "%s Could not read mime multipart request: %s".formatted(createAbortMessage(remoteUser, HttpStatus.BAD_REQUEST.value()), e.getMessage()), e);
			response.sendError(HttpStatus.BAD_REQUEST.value(), "Could not read mime multipart request");
			return null;
		}

		// If no multipartBodyName was found, but the value was provided. Body has to be set to something...
		if (body == null) {
			return Message.nullMessage();
		}
		return body;
	}

	@NonNull
	private Map<String, Object> extractRequestParams(HttpServletRequest request, ApiListener listener) {
		if (listener.getAllowedParameterSet().isEmpty() && !listener.isAllowAllParams()) {
			return Map.of();
		}
		Map<String, Object> params = new HashMap<>();
		Enumeration<String> paramNames = request.getParameterNames();
		while (paramNames.hasMoreElements()) {
			String paramName = paramNames.nextElement();
			if (!listener.isParameterAllowed(paramName)) {
				LOG.warn("Request contains parameter [{}] which is not allowed", paramName);
				continue;
			}
			String[] paramList = request.getParameterValues(paramName);
			if (paramList.length > 1) { // contains multiple items
				List<String> valueList = List.of(paramList);
				if (LOG.isTraceEnabled()) {
					List<String> logValueList = valueList.stream()
							.map(StringEscapeUtils::escapeJava)
							.toList();
					LOG.trace("setting queryParameter [{}] to {}", StringEscapeUtils.escapeJava(paramName), logValueList);
				}
				params.put(paramName, valueList);
			} else {
				String paramValue = request.getParameter(paramName);
				LOG.trace("setting queryParameter [{}] to [{}]", ()->paramName, ()->StringEscapeUtils.escapeJava(paramValue));
				params.put(paramName, paramValue);
			}
		}
		return params;
	}

	private String extractHeaderParamsAsXml(HttpServletRequest request, ApiListener listener) {
		XmlBuilder headersXml = new XmlBuilder("headers");
		List<String> params = StringUtil.split(listener.getHeaderParams());
		for (String headerParam : params) {
			if (IGNORE_HEADERS.contains(headerParam)) {
				continue;
			}
			String headerValue = request.getHeader(headerParam);
			try {
				XmlBuilder headerXml = new XmlBuilder("header");
				headerXml.addAttribute("name", headerParam);
				headerXml.setValue(headerValue.trim());
				headersXml.addSubElement(headerXml);
			}
			catch (Exception e) {
				LOG.info("unable to convert header to xml name[{}] value[{}], exception message: {}", headerParam, headerValue, e.getMessage());
			}
		}
		return headersXml.asXmlString();
	}

	private static @NonNull MimeType determineContentType(PipeLineSession messageContext, ApiListener listener, Message result) {
		if (listener.getProduces() == MediaTypes.ANY) {
			String contentType = messageContext.getString("contentType");
			if(StringUtils.isNotEmpty(contentType)) {
				try {
					return MimeType.valueOf(contentType);
				} catch (InvalidMimeTypeException e) {
					LOG.warn("unable to parse mimetype from SessionKey [contentType] value [{}]", contentType, e);
				}
			}
			MimeType providedContentType = MessageUtils.getMimeType(result); // MimeType might be known
			if (providedContentType != null) {
				return providedContentType;
			}
		} else if (listener.getProduces() == MediaTypes.DETECT) {
			MimeType computedContentType = MessageUtils.computeMimeType(result); // Calculate MimeType
			if (computedContentType != null) {
				return computedContentType;
			}
		}
		return listener.getContentType();
	}

	/**
	 * Write the result to the response, if any data is available. If no data is
	 * available, then the output-stream or output-writer of the response will not
	 * be accessed and the method returns false. If data is available, the method
	 * returns true and the data will be
	 * written to the output-stream if the message is binary or to the output-writer
	 * otherwise.
	 *
	 * @param response {@link HttpServletResponse} to which data should be written. If
	 *                                            no data is available, the output-stream or
	 *                                            output-writer will not be accessed.
	 * @param result {@link Message} whose data will be written to the response, if any is available.
	 * @return {@code true} if data was written, {@code false} if not.
	 * @throws IOException Thrown if reading or writing to / from any of the streams throws  an IOException.
	 */
	private static boolean writeToResponseStream(ApiListener listener, HttpServletResponse response, Message result, PipeLineSession session) throws IOException {
		response.resetBuffer();
		for (String headerName : listener.getResponseHeaderSessionKeySet()) {
			String headerValue = session.getString(headerName);
			if (StringUtils.isNotBlank(headerValue)) {
				response.addHeader(headerName, headerValue);
			}
		}
		HttpEntity entity = listener.getResponseEntityBuilder().create(result, null, session);

		long contentLength = entity.getContentLength();
		if (contentLength == 0L) {
			return false;
		}
		if (contentLength != Message.MESSAGE_SIZE_UNKNOWN) {
			response.setContentLengthLong(contentLength);
		}

		// Content-type might not be same as set before if we have a form. However, it might also not be set.
		if (entity.getContentType() != null) {
			response.setContentType(entity.getContentType().getValue());
		}
		entity.writeTo(response.getOutputStream());

		// After reading the entire entity, we may have a more accurate value for content-length before flushing the output.
		if (entity.getContentLength() != contentLength) {
			response.setContentLengthLong(entity.getContentLength());
		}
		return true;
	}

	private String getHeaderOrDefault(HttpServletRequest request, String headerName, Supplier<String> defaultValueSupplier) {
		if (StringUtils.isBlank(headerName)) {
			return defaultValueSupplier.get();
		}
		final String headerValue = request.getHeader(headerName);
		return StringUtils.isNotBlank(headerValue) ? headerValue : defaultValueSupplier.get();
	}

	private String buildAllowedMethodsHeader(Set<ApiListener.HttpMethod> methods) {
		StringBuilder methodsBuilder = new StringBuilder();
		methodsBuilder.append("OPTIONS");
		for (ApiListener.HttpMethod mtd : methods) {
			if (mtd != ApiListener.HttpMethod.OPTIONS) {
				methodsBuilder
					.append(", ")
					.append(mtd);
			}
		}
		return methodsBuilder.toString();
	}

	/**
	 * Tomcat matches /api to /api/*. Not every application server does this. In order to both fix
	 * {@link URLRequestMatcher Authentication request matching} and the different Application Servers
	 * matching on different methods, explicitly add `/api`.
	 */
	@Override
	public String getUrlMapping() {
		return "/api/*";
	}

	private String createAbortMessage(String remoteUser, int statusCode) {
		StringBuilder message = new StringBuilder("Aborting request ");
		if(StringUtils.isNotEmpty(remoteUser)) {
			message
				.append("issued by [")
				.append(remoteUser)
				.append("] ");
		}
		message
			.append("with status code [")
			.append(statusCode)
			.append("], ");
		return message.toString();
	}
}
