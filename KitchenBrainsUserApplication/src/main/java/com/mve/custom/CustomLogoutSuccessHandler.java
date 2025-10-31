package com.mve.custom;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.client.RestTemplate;

import com.mve.dto.UserDetailsCustom;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

//public class CustomLogoutSuccessHandler implements LogoutSuccessHandler {
//	@Value("${spring.application.name}")
//	private String appName;
//
//	@Value("${app.logout.url}")
//	private String logoutUrlPpy;
//
//	@Value("${app.connection.port}")
//	private String connectPort;
//
//	private static final Logger logger = LoggerFactory.getLogger(CustomLogoutSuccessHandler.class);
//
//	@Override
//	public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
//			throws IOException {
//
//		if (authentication != null && authentication.getPrincipal() instanceof UserDetailsCustom userDetails) {
//			String username = userDetails.getUsername(); // From your UserDetailsCustom
//			String ipAddress = userDetails.getIpAddress(); // Custom field you set earlier
//			String appName = userDetails.getAppName(); // Custom field as well
//
//			logger.info("User '{}' from IP '{}' and app '{}' logged out.", username, ipAddress, appName);
//			String logoutUrl = "http://" + ipAddress + ":" + connectPort + logoutUrlPpy;
//
//			notifyLogout(logoutUrl);
//		} else {
//			logger.warn("Logout triggered without an authenticated user.");
//		}
//		// Redirect to login page
//		response.sendRedirect(appName + "/login");
//
//		logger.info("logout status:  response.sendRedirect(\"/login\");.");
//	}
//
//	public void notifyLogout(String logoutUrl) {
//
//		String message = "logged out successfully";
//		logger.info("\nlogged out URL :"+ logoutUrl+"\n logged out message :"+ message);
//		// Set headers 
//		HttpHeaders headers = new HttpHeaders();
//		headers.setContentType(MediaType.TEXT_PLAIN);
//
//		// Create request entity
//		HttpEntity<String> requestEntity = new HttpEntity<>(message, headers);
//
//		// Send POST request
//		RestTemplate restTemplate = new RestTemplate();
//		try {
//			ResponseEntity<String> response = restTemplate.exchange(logoutUrl, HttpMethod.POST, requestEntity,
//					String.class);
//			System.out.println("Server response: " + response.getBody());
//		} catch (Exception ex) {
//			ex.printStackTrace();
//			System.err.println("Logout notify failed: " + ex.getMessage());
//		}
//	}
//
//}

public class CustomLogoutSuccessHandler implements LogoutSuccessHandler {

    private static final Logger logger = LoggerFactory.getLogger(CustomLogoutSuccessHandler.class);

    @Value("${app.logout.url}")
    private String logoutUrlPath;

    @Value("${app.connection.port}")
	private String connectPort;
    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {

        if (authentication != null && authentication.getPrincipal() instanceof UserDetailsCustom userDetails) {

            String username = userDetails.getUsername();
            String ipAddress = userDetails.getIpAddress();
            String appName = userDetails.getAppName();

            logger.info("User '{}' from IP '{}' and app '{}' logged out.", username, ipAddress, appName);

            // Build the logout URL → example: http://192.168.0.105:9080/logout
            try {
		            String logoutUrl = "http://" + ipAddress + ":9080/logout" ;

                logger.info("Final logout URL: {}", logoutUrl);

                // Background async call (so user redirect is not delayed)
                CompletableFuture.runAsync(() -> sendLogoutNotification(logoutUrl));

            } catch (Exception e) {
                logger.error("Failed to build logout URL: {}", e.getMessage(), e);
            }

        } else {
            logger.warn("Logout triggered without an authenticated user.");
        }

        // Redirect user to login page after logout
        response.sendRedirect(request.getContextPath() + "/login");
        logger.info("Redirected to login page after logout.");
    }

    /**
     * Sends POST message to the device about logout.
     */
    private void sendLogoutNotification(String logoutUrl) {
        logger.info("Sending logout POST → {}", logoutUrl);

        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_PLAIN);

        HttpEntity<String> requestEntity = new HttpEntity<>(null, headers); // No body needed

        try {
            ResponseEntity<String> response =
                    restTemplate.exchange(logoutUrl, HttpMethod.POST, requestEntity, String.class);
            logger.info("Logout device response: {}", response.getBody());
        } catch (Exception ex) {
            logger.error("Logout notify failed: {}", ex.getMessage(), ex);
        }
    }
}