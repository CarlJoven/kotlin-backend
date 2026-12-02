package com.main.mybackend.ratelimit

import com.main.mybackend.configs.RateLimitProperties
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.server.PathContainer
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import org.springframework.web.util.pattern.PathPattern
import org.springframework.web.util.pattern.PathPatternParser
import reactor.core.publisher.Mono

/**
 * Applies [RateLimitProperties] to every request, keyed by client IP. Over the limit: 429 with
 * `Retry-After` and the usual `{"error": ...}` JSON body. Allowed responses carry
 * `X-RateLimit-Limit` / `X-RateLimit-Remaining`.
 *
 * Ordered after the Spring Security filter chain (order -100), so CORS headers are already on the
 * response when a 429 is written (otherwise browsers report a CORS error instead). Requests the
 * security chain rejects with 401 never reach this filter, which is fine: they did no work.
 *
 * The client IP is the TCP peer address. Behind a load balancer or reverse proxy, enable
 * `server.forward-headers-strategy: framework` so it reflects X-Forwarded-For; otherwise every
 * client shares the proxy's IP and therefore one bucket.
 */
@Component
@Order(0)
class RateLimitFilter(private val properties: RateLimitProperties) : WebFilter {

    private class CompiledRule(val rule: RateLimitProperties.Rule, val patterns: List<PathPattern>, val methods: Set<String>)

    private val limiter = RateLimiter(properties.maxTrackedClients)
    private val rules: List<CompiledRule> = properties.rules.map(::compile)
    private val defaultRule = compile(properties.defaultLimit)

    override fun filter(exchange: ServerWebExchange, chain: WebFilterChain): Mono<Void> {
        val request = exchange.request
        // CORS preflights are answered by the security chain and cost nothing.
        if (!properties.enabled || request.method == HttpMethod.OPTIONS) return chain.filter(exchange)

        val path = request.path.pathWithinApplication()
        val method = request.method.name()
        val compiled = rules.firstOrNull { it.matches(method, path) } ?: defaultRule
        val clientIp = request.remoteAddress?.address?.hostAddress ?: "unknown"

        val decision = limiter.tryConsume(compiled.rule, clientIp)
        val response = exchange.response
        response.headers.set(HEADER_LIMIT, decision.limit.toString())
        response.headers.set(HEADER_REMAINING, decision.remaining.toString())

        if (decision.allowed) return chain.filter(exchange)

        response.statusCode = HttpStatus.TOO_MANY_REQUESTS
        response.headers.set(HttpHeaders.RETRY_AFTER, decision.retryAfterSeconds.toString())
        response.headers.contentType = MediaType.APPLICATION_JSON
        val body = response.bufferFactory().wrap(TOO_MANY_REQUESTS_BODY)
        return response.writeWith(Mono.just(body))
    }

    private fun CompiledRule.matches(method: String, path: PathContainer): Boolean =
        (methods.isEmpty() || method in methods) && (patterns.isEmpty() || patterns.any { it.matches(path) })

    private fun compile(rule: RateLimitProperties.Rule) = CompiledRule(
        rule = rule,
        patterns = rule.paths.map(PathPatternParser.defaultInstance::parse),
        methods = rule.methods.map(String::uppercase).toSet(),
    )

    private companion object {
        const val HEADER_LIMIT = "X-RateLimit-Limit"
        const val HEADER_REMAINING = "X-RateLimit-Remaining"
        val TOO_MANY_REQUESTS_BODY = """{"error":"Too many requests, please try again later"}""".toByteArray(Charsets.UTF_8)
    }
}
