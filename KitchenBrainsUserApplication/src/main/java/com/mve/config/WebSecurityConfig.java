package com.mve.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;

import com.mve.custom.CustomLogoutSuccessHandler;
import com.mve.service.IpAddressService;


@Configuration
@EnableWebSecurity
public class WebSecurityConfig {
	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
		    .csrf(csrf -> csrf.disable())
			.authorizeHttpRequests((requests) -> requests
				.requestMatchers("/", "/home").permitAll()
				.requestMatchers("/images/**").permitAll()
				.requestMatchers("/css/**").permitAll()
				.requestMatchers("/jss/**").permitAll()
				.anyRequest().authenticated()
			)
			.formLogin((form) -> form
					.loginPage("/login")
					.defaultSuccessUrl("/hello?continue", true) // Redirect after successful login
					.permitAll()
				)
			

//			.logout(logout -> logout
//			.logoutUrl("/logout")
//            .logoutSuccessUrl("/login?logout") // Redirect to login page with a logout parameter
//			.logoutSuccessHandler(new CustomLogoutSuccessHandler()) // Optional: Return 200 OK on successful logout
//            .invalidateHttpSession(true) // Invalidate the HTTP session
//            .deleteCookies("JSESSIONID") // Delete session cookies
//            .permitAll()
//	)
	// Configure HTTP Basic authentication (if applicable for APIs)
    // .httpBasic(Customizer.withDefaults()) 
	
	// Configure session management (e.g., to prevent session fixation attacks)
				.logout((logout) -> logout
						.logoutSuccessHandler(new CustomLogoutSuccessHandler())	// Optional: Return 200 OK on successful logout
						.permitAll()
						)
				.sessionManagement(session -> session
		                .sessionFixation().migrateSession()
		            )
				
		            .headers(headers -> headers
		            		.cacheControl(cache -> cache.disable())
		            		.frameOptions(frame -> frame.sameOrigin())// Prevent clickjacking
		            )
					;

		return http.build();
	}

//	@Bean
//	public UserDetailsService userDetailsService() {
//		UserDetails user =
//			 User.withDefaultPasswordEncoder()
//				.username("user")
//				.password("password")
//				.roles("USER")
//				.build();
//		return new InMemoryUserDetailsManager(user);
//	}
	
	@Autowired
    private IpAddressService ipAddressService;
	
	@Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(); // Or another strong password encoder
    }

	@Bean
    public DaoAuthenticationProvider authenticationProvider() {
		DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
		authProvider.setUserDetailsService(ipAddressService);
        authProvider.setPasswordEncoder(passwordEncoder());
		return authProvider;
	}
	
	@Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
	
}