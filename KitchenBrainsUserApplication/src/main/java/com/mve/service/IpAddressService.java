package com.mve.service;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

import com.mve.dto.IPAddress;
import com.mve.dto.UserDetailsCustom;

@Service
public class IpAddressService implements UserDetailsService {

	private static final Logger logger = LoggerFactory.getLogger(IpAddressService.class);
	@Value("${app.download.path}")
	private String downloadpath;
	
//	@Value("${app.download.filename}")
//	private String downloadedfilename;
	
	@Value("${app.connectionstatus.timeout}")
	private int timeoutMillis;
	
	@Value("${app.connection.url}")
	private String connectUrlPpy;
	
	@Value("${app.connection.port}")
	private String connectPort;
	
	@Value("${app.download.url}")
	private String downloadUrlPpy;
	
	@Value("${spring.application.name}")
    private String appName;
	
	@Override
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		IPAddress ipAddress = validateIPADDRESS(username);

		List<GrantedAuthority> authorities = (List<GrantedAuthority>) getAdminAuthorities();
		UserDetailsCustom userDetailsCustom =  new UserDetailsCustom(ipAddress.getUsername(), 
																		ipAddress.getPassword(),
																		true, true, true, true, authorities);
		userDetailsCustom.setIpAddress(username);
		userDetailsCustom.setAppName(appName);
		logger.info("userDetailsCustom:: "+userDetailsCustom.getIpAddress());
		return userDetailsCustom;
	}

	private Collection<? extends GrantedAuthority> getAdminAuthorities() {
		List<String> roles = List.of("ROLE_ADMIN", "ROLE_USER", "PRIVILEGE_READ_DATA","USER");
		return roles.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
	}

	private IPAddress validateIPADDRESS(String username) {
		BCryptPasswordEncoder bCryptPasswordEncoder = new BCryptPasswordEncoder();
		String password = bCryptPasswordEncoder.encode(username);
		IPAddress ipAddress = new IPAddress(username,password);
		logger.info("I am here with:: "+ipAddress.toString());
		
		boolean connectStatus = connectToIPAddress(username,timeoutMillis,false,ipAddress);
		 if(!connectStatus) {
			 logger.info("Connection Failed for the IPAdress:: "+username);
			 throw new UsernameNotFoundException("User not found: " + username);
		 }
		 else {
			 logger.info("Connected to the IPAdress:: "+username);
			 //ipAddress.setUsername("grill");
		 }
		
		return ipAddress;
	}
	private boolean connectToIPAddress(String ipAddress, int timeoutMillis, boolean useSsl, IPAddress ipAddress2) {
	    try {
	        logger.error("Before Response from URL: " + ipAddress2.getUsername());

	        InetAddress inetAddress = InetAddress.getByName(ipAddress);
	        boolean connectStatus = inetAddress.isReachable(timeoutMillis);
	        if (connectStatus) {
	        	 try {
		        	
	        		 //start getting pinging station name 
		            String scheme = useSsl ? "https" : "http";
		            String connectUrl = scheme + "://" + ipAddress + ":" + connectPort + connectUrlPpy;
		            logger.info("url: " + connectUrl);
	
		            WebClient webClient = WebClient.create();
		            String deviceResponse = webClient.get()
		                    .uri(connectUrl)
		                    .retrieve()
		                    .bodyToMono(String.class)
		                    .block(); // waits for response
	
		            logger.info("Device Response: " + deviceResponse);
		            ipAddress2.setUsername(deviceResponse);
		            logger.info("After Response from URL: " + ipAddress2.getUsername());
		          	//End getting pinging station name 
		            
		           
		            //start tomcat server download
		            String downloadedfilename = deviceResponse.trim().replaceAll("\\s+", "_");
		            downloadedfilename = downloadedfilename + ".zip";
		            logger.info("downloadedfilename: " + downloadedfilename);
		            String downloadUrl = scheme + "://" + ipAddress + ":" + connectPort + downloadUrlPpy;
		            logger.info("downloadUrl: " + downloadUrl);
            
		            logger.info("before downloadUrl : " + downloadUrl+" file path : "+downloadedfilename);
		            downloadAndSaveZip(downloadUrl,downloadedfilename);
		            logger.info("after  downloadUrl : " + downloadUrl+" file path : "+downloadedfilename);
		            //End tomcat server download

				} catch (Exception e) {
					logger.error("Connection error", e);
					connectStatus = false;
				}
	            
	            
	            
	        }
	        return connectStatus;
	    } catch (Exception e) {
	        logger.error("Connection error", e);
	        return false;
	    }
	}

	private void downloadAndSaveZip(String fileUrl, String fileName) throws IOException {
	    RestTemplate restTemplate = new RestTemplate();
	    Path targetLocation = Paths.get(downloadpath).resolve(fileName);

	    // Stream the ZIP file directly into targetLocation
	    ResponseEntity<Resource> response = restTemplate.exchange(
	            fileUrl,
	            HttpMethod.GET,
	            null,
	            Resource.class
	    );

	    Resource resource = response.getBody();
	    if (resource == null) {
	        throw new IOException("Failed to download file: " + fileUrl);
	    }

	    // Step 1: Download the ZIP file
	    try (InputStream in = resource.getInputStream();
	         BufferedInputStream bis = new BufferedInputStream(in);
	         FileOutputStream fos = new FileOutputStream(targetLocation.toFile());
	         BufferedOutputStream bos = new BufferedOutputStream(fos, 64 * 1024)) {

	        byte[] buffer = new byte[64 * 1024]; // 64 KB buffer
	        int bytesRead;
	        while ((bytesRead = bis.read(buffer)) != -1) {
	            bos.write(buffer, 0, bytesRead);
	        }
	    }

	    logger.info("Downloaded ZIP to: " + targetLocation);

	    // Step 2: Unzip into a folder with same name (without .zip) inside downloadpath
	    String baseName = fileName.endsWith(".zip") ? fileName.substring(0, fileName.length() - 4) : fileName;
	    Path unzipPath = Paths.get(downloadpath).resolve(baseName);

	    if (!Files.exists(unzipPath)) {
	        Files.createDirectories(unzipPath);
	    }

	    try (ZipInputStream zis = new ZipInputStream(new FileInputStream(targetLocation.toFile()))) {
	        ZipEntry zipEntry;
	        byte[] buffer = new byte[64 * 1024]; // 64 KB buffer

	        while ((zipEntry = zis.getNextEntry()) != null) {
	            Path newFilePath = unzipPath.resolve(zipEntry.getName()).normalize();

	            if (zipEntry.isDirectory()) {
	                Files.createDirectories(newFilePath);
	            } else {
	                Files.createDirectories(newFilePath.getParent());
	                try (FileOutputStream fos = new FileOutputStream(newFilePath.toFile());
	                     BufferedOutputStream bos = new BufferedOutputStream(fos, 64 * 1024)) {
	                    int len;
	                    while ((len = zis.read(buffer)) > 0) {
	                        bos.write(buffer, 0, len);
	                    }
	                }
	            }
	            zis.closeEntry();
	        }
	    }

	    logger.info("Unzipped successfully to: " + unzipPath);
	}


	
}