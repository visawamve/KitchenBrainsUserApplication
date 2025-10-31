package com.mve.controller;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.exc.StreamReadException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DatabindException;
import com.fasterxml.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api")
public class DashBoardController {
	@Value("${app.download.path}")
	private String downloadpath;

	@Value("${app.connection.port}")
	private String connectPort;

	@Value("${app.upload.url}")
	private String uploadUrlPpy;

	@Value("${app.upload.zipFilename}")
	private String zipFilename;

	@Value("${app.upload.zipFolder}")
	private String uploadZipFolder;

	private static final Logger logger = LoggerFactory.getLogger(DashBoardController.class);

	@PostMapping("/uploadImage")
	public ResponseEntity<Map<String, String>> uploadImage(@RequestParam("file") MultipartFile file,
			@RequestParam("stationame") String stationame) {
		if (file.isEmpty()) {
			logger.info("Upload failed: No file received.");
			return ResponseEntity.badRequest().body(Map.of("error", "Empty file"));
		}

		logger.info("Upload started: File received successfully.and station name" + stationame);
		Path targetLocation = Paths.get(downloadpath);
		logger.info("Base target location: {}", targetLocation.toString());

		try {
			// <-- fixed line here
			Path uploadDir = targetLocation.resolve(stationame + "/TcpTTProductExportPC/food/");
			if (!Files.exists(uploadDir)) {
				Files.createDirectories(uploadDir);
				logger.info("Upload directory created: {}", uploadDir.toString());
			} else {
				logger.info("Upload directory exists: {}", uploadDir.toString());
			}

			String originalName = file.getOriginalFilename();
			logger.info("Original file name: {}", originalName);

			int dotIndex = originalName.lastIndexOf('.');
			String name = (dotIndex == -1) ? originalName : originalName.substring(0, dotIndex);
			String extension = (dotIndex == -1) ? "" : originalName.substring(dotIndex);

			String newFileName = originalName;
			Path targetPath = uploadDir.resolve(newFileName);
			int counter = 1;

			while (Files.exists(targetPath)) {
				newFileName = name + "_" + counter + extension;
				targetPath = uploadDir.resolve(newFileName);
				counter++;
				logger.info("Duplicate file detected. Trying new file name: {}", newFileName);
			}

			Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
			logger.info("File saved successfully at: {}", targetPath.toString());

			return ResponseEntity.ok(Map.of("fileName", newFileName));
		} catch (Exception e) {
			logger.error("Failed to upload image due to exception: ", e);
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body(Map.of("error", "Failed to upload image"));
		}
	}

	@PostMapping("/saveRecipesData")
	public ResponseEntity<String> saveRecipesData(@RequestParam(value = "file", required = false) MultipartFile file,
			@RequestParam(value = "buildfile", required = false) MultipartFile buildFile,
			@RequestParam Map<String, MultipartFile> stageImageFiles, // capture all stage files
			@RequestParam("stationame") String stationame, @RequestParam("updatedRecipe") String updatedRecipe) {

		logger.info("file : " + file.getOriginalFilename());
		logger.info("buildfile : " + buildFile.getOriginalFilename());
		logger.info("stationame : " + stationame);
		logger.info("updatedRecipe raw : " + updatedRecipe);

		ObjectMapper mapper = new ObjectMapper();
		Map<String, Object> map;
		try {
			map = mapper.readValue(updatedRecipe, new TypeReference<>() {
			});
		} catch (IOException e) {
			logger.error("Failed to parse updatedRecipe JSON: " + e.getMessage());
			return ResponseEntity.badRequest().body("Invalid updatedRecipe JSON");
		}

		int productSerialNo = ((Number) map.get("ProductSerialNo")).intValue();
		logger.info("ProductSerialNo to update: " + productSerialNo);

		// Handle file upload if present
		if (file != null && !file.isEmpty()) {
			try {
				Path uploadDir = Paths.get(downloadpath, stationame, "TcpTTProductExportPC", "food");
				Files.createDirectories(uploadDir);

				String cleanFileName = file.getOriginalFilename();
				Path targetPath = uploadDir.resolve(cleanFileName);
				Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

				logger.info("File saved at: " + targetPath);

				// update JSON field
				map.put("ImageName", "./food/" + cleanFileName);

			} catch (IOException e) {
				logger.error("Failed to save file: " + e.getMessage());
				return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving image file");
			}
		}
		// Handle buildFile upload if present
		if (buildFile != null && !buildFile.isEmpty()) {
			try {
				Path uploadDir = Paths.get(downloadpath, stationame, "TcpTTProductExportPC", "ProImages");
				Files.createDirectories(uploadDir);

				String cleanFileName = buildFile.getOriginalFilename();
				Path targetPath = uploadDir.resolve(cleanFileName);
				Files.copy(buildFile.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

				logger.info("File saved at: " + targetPath);

				// update JSON field
				map.put("ProcedureImageName", "./ProImages/" + cleanFileName);

			} catch (IOException e) {
				logger.error("Failed to save file: " + e.getMessage());
				return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving image file");
			}
		}
		// Handle stage images
		List<String> stageImageNames = new ArrayList<>();
		for (int i = 0; i < 5; i++) { // assuming 5 stages
			String paramName = "stageImageFile" + i;
			MultipartFile stageFile = stageImageFiles.get(paramName);
			if (stageFile != null && !stageFile.isEmpty()) {
				try {
					Path uploadDir = Paths.get(downloadpath, stationame, "TcpTTProductExportPC", "food");
					Files.createDirectories(uploadDir);

					String cleanFileName = stageFile.getOriginalFilename();
					Path targetPath = uploadDir.resolve(cleanFileName);
					Files.copy(stageFile.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

					logger.info("Stage" + i + "file saved at: " + targetPath);

					// add path for JSON
					stageImageNames.add("./food/" + cleanFileName);

				} catch (IOException e) {
					logger.error("Failed to save stage file: " + e.getMessage());
					stageImageNames.add(""); // fallback to empty if failed
				}
			} else {
				stageImageNames.add(""); // no image
			}
		}
		map.put("StageImageName", stageImageNames);

		// Load existing JSON database
		Path jsonFilePath = Paths.get(downloadpath, stationame, "TcpTTProductExportPC", "fonts",
				"RecipeDatabase1.json");
		File file1 = jsonFilePath.toFile();

		List<Map<String, Object>> products;
		try {
			products = mapper.readValue(file1, new TypeReference<>() {
			});
		} catch (IOException e) {
			logger.error("Failed to load RecipeDatabase1.json: " + e.getMessage());
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error loading product database");
		}

		// Update product
		boolean updated = false;
		for (Map<String, Object> product : products) {
			if (product.containsKey("ProductSerialNo")
					&& ((Number) product.get("ProductSerialNo")).intValue() == productSerialNo
					&& productSerialNo != -1) {
				logger.info("Updating product " + productSerialNo);
				// Merge all fields from incoming recipe map
				for (Map.Entry<String, Object> entry : map.entrySet()) {
					product.put(entry.getKey(), entry.getValue());
				}
				updated = true;
				break;
			}
		}
		if (updated) {
			try {
				mapper.writerWithDefaultPrettyPrinter().writeValue(file1, products);
				logger.info("Product updated and saved");
				return ResponseEntity.ok("Product updated successfully!");
			} catch (IOException e) {
				logger.error("Failed to save updated JSON: " + e.getMessage());
				return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving product database");
			}
		} else {
			// Handle append case when ProductSerialNo == -1
			if (productSerialNo == -1) {
				logger.info("Appending new recipe to product list");
				// Assign a new ProductSerialNo (auto-increment)
				int newSerialNo = products.stream().mapToInt(p -> ((Number) p.get("ProductSerialNo")).intValue()).max()
						.orElse(0) + 1;
				map.put("ProductSerialNo", newSerialNo);
				products.add(map);
				try {
					mapper.writerWithDefaultPrettyPrinter().writeValue(file1, products);
					logger.info("New product appended and saved with SerialNo " + newSerialNo);
					return ResponseEntity.ok("New product added successfully!");
				} catch (IOException e) {
					logger.error("Failed to save new product JSON: " + e.getMessage());
					return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
							.body("Error saving new product database");
				}
			} else {
				return ResponseEntity.ok("Product with ProductSerialNo not found.");
			}
		}
	}

	@PostMapping("/deleteRecipeData")
	public ResponseEntity<String> deleteRecipeData(@RequestParam("stationame") String stationame,
			@RequestParam("deletedRecipe") int deletedRecipe) {
		logger.info("Data received successfully!!! " + deletedRecipe);
		String response = "RecipeData Deleted Succussfully!!!";

		logger.info("stationame : " + stationame);

		int productSerialNo = deletedRecipe;
		logger.info("ProductSerialNo to update: " + productSerialNo);

		// Load existing JSON database
		Path jsonFilePath = Paths.get(downloadpath, stationame, "TcpTTProductExportPC", "fonts",
				"RecipeDatabase1.json");
		File file1 = jsonFilePath.toFile();

		ObjectMapper mapper = new ObjectMapper();
		List<Map<String, Object>> products;
		try {
			products = mapper.readValue(file1, new TypeReference<>() {
			});
		} catch (IOException e) {
			logger.error("Failed to load RecipeDatabase1.json: " + e.getMessage());
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error loading product database");
		}

		// Update product
		boolean deleted = false;
		for (Iterator<Map<String, Object>> iterator = products.iterator(); iterator.hasNext();) {
			Map<String, Object> product = iterator.next();

			// Perform a safe check for the serial number
			if (product.get("ProductSerialNo") instanceof Integer) {
				Integer serialNumber = (Integer) product.get("ProductSerialNo");
				if (serialNumber.intValue() == productSerialNo) {
					iterator.remove(); // Safely remove the current element
					deleted = true;
				}
			}
		}

		if (deleted) {
			try {
				IntStream.range(0, products.size()).forEach(i -> products.get(i).put("ProductSerialNo", i));

				mapper.writerWithDefaultPrettyPrinter().writeValue(file1, products);
				logger.info("Product updated and saved");
				response = "Product with ProductSerialNo " + productSerialNo + " deleted successfully!!!";
			} catch (IOException e) {
				logger.error("Failed to delete from  JSON: " + e.getMessage());
				return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
						.body("Error deleting from product database");
			}
		} else {
			response = "Product with ProductSerialNo " + productSerialNo + " not found!!!";
		}

		logger.info(response);
		return ResponseEntity.ok(response);
	}

	@PostMapping("/saveDeviceSettings")
	public ResponseEntity<String> saveDeviceSettings(@RequestParam("stationame") String stationName,
			@RequestParam("updatedSettings") String updatedSettingsRaw) {

		logger.info("Station Name: {}", stationName);
		logger.info("Updated Settings (Raw): {}", updatedSettingsRaw);

		ObjectMapper mapper = new ObjectMapper();
		Map<String, Object> updatedSettings;

		try {
			updatedSettings = mapper.readValue(updatedSettingsRaw, new TypeReference<>() {
			});
		} catch (IOException e) {
			logger.error("Failed to parse updatedSettings JSON: {}", e.getMessage());
			return ResponseEntity.badRequest().body("Invalid updatedSettings JSON");
		}

		Path settingsFilePath = Paths.get(downloadpath, stationName, "TcpTTProductExportPC", "Config",
				"ConfigParameter.txt");

		try {
			// Ensure parent directory exists
			Files.createDirectories(settingsFilePath.getParent());

			// Always clear file before writing (truncate or recreate)
			Files.deleteIfExists(settingsFilePath);
			Files.createFile(settingsFilePath);

			// Write all parameters as key,value pairs
			StringBuilder updatedContent = new StringBuilder();
			for (Map.Entry<String, Object> entry : updatedSettings.entrySet()) {
				updatedContent.append(entry.getKey()).append(",").append(entry.getValue()).append("\n");
			}

			Files.writeString(settingsFilePath, updatedContent.toString(), StandardOpenOption.TRUNCATE_EXISTING);

			logger.info(" Device settings written freshly to: {}", settingsFilePath);
			return ResponseEntity.ok("Device settings saved successfully!");

		} catch (IOException e) {
			logger.error(" Failed to save device settings: {}", e.getMessage());
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving device settings");
		}
	}

	@PostMapping("/saveAlerts")
	public ResponseEntity<String> saveAlerts(
			@RequestParam(value = "alertfile", required = false) MultipartFile alertFile,
			@RequestParam("stationame") String stationName, @RequestParam("alertsText") String alertsText) {
		logger.info(" file : Data received successfully!!! ::" + alertFile.getOriginalFilename());

		if (alertFile != null && !alertFile.isEmpty()) {
			try {
				Path uploadDir = Paths.get(downloadpath, stationName, "TcpTTProductExportPC", "food");
				Files.createDirectories(uploadDir);

				String cleanFileName = alertFile.getOriginalFilename();
				Path targetPath = uploadDir.resolve(cleanFileName);
				Files.copy(alertFile.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

				logger.info("File saved at: " + targetPath);

			} catch (IOException e) {
				logger.error("Failed to save file: " + e.getMessage());
				return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving image file");
			}
		}

		Path alertsFilePath = Paths.get(downloadpath, stationName, "TcpTTProductExportPC", "Config",
				"AlertMessageInfo.txt");
		try {
			Files.createDirectories(alertsFilePath.getParent());

			// Clear file before writing
			Files.deleteIfExists(alertsFilePath);
			Files.createFile(alertsFilePath);

			// Write the text
			Files.writeString(alertsFilePath, alertsText, StandardOpenOption.TRUNCATE_EXISTING);

			return ResponseEntity.ok("Alerts saved successfully!");

		} catch (IOException e) {
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body("Failed to save alerts: " + e.getMessage());
		}
	}


	@PostMapping("/saveUserGroupDetails")
	public ResponseEntity<String> saveUserGroupDetails(@RequestParam("stationName") String stationName,
			@RequestParam("updatedUserGroups") String updatedUserGroups) {

		logger.info("Saving UserGroupDetails for station: {}", stationName);

		try {
			// Define the target file path
			Path configDir = Paths.get(downloadpath, stationName, "TcpTTProductExportPC", "Config");
			Files.createDirectories(configDir);

			Path userGroupFile = configDir.resolve("UserGroupConfigInfo.txt");

			// Clear existing file content and write new data
			try (BufferedWriter writer = Files.newBufferedWriter(userGroupFile, StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

				writer.write(updatedUserGroups.trim());
				writer.newLine();
			}

			logger.info(" UserGroupDetails.txt updated successfully at {}", userGroupFile);
			return ResponseEntity.ok("UserGroupDetails updated successfully!");

		} catch (IOException e) {
			logger.error(" Failed to save UserGroupDetails.txt: {}", e.getMessage());
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body("Error saving UserGroupDetails.txt: " + e.getMessage());
		}
	}

	@PostMapping("/handleTransferRequest")
	public ResponseEntity<String> handleTransferRequest(
			@RequestBody(required = false) Map<String, String> requestBody) {
		logger.info("Data received successfully!!! " + requestBody);
		boolean hasError = false;
//		String folderName = requestBody.get("folderName");
		String stationName = requestBody.get("folderName");
		stationName = stationName.replaceAll("^\"|\"$", "");

		String ipAddress = requestBody.get("IpAddress");
		logger.info("stationName :: " + stationName + "ipAddress :: " + ipAddress);

		String response = "File Transferred Succussfully!!!";

		Path targetLocation = Paths.get(downloadpath);
		logger.info("targetLocation :: " + targetLocation.toString());

		String folder2Zip = stationName + uploadZipFolder;
		logger.info("folder2Zip :: " + folder2Zip);

		// Folder you want to zip
		String sourceFolder = targetLocation.resolve(folder2Zip).toString();
		logger.info("sourceFolder :: " + sourceFolder);

		// Put the zip inside the same downloadpath folder
		String zipFile = targetLocation.resolve(stationName + "/" + zipFilename).toString();

		try {
			zipFolder(sourceFolder, zipFile);
			logger.info("Zipped successfully in:: " + zipFile);

			String uploadUrl = "http://" + ipAddress + ":" + connectPort + uploadUrlPpy;

			Path zipFilepath = targetLocation.resolve(stationName + "/" + zipFilename);

			logger.info(" before uploadUrl :: " + uploadUrl + "zipFilepath :: " + zipFilepath.toString());

			uploadFile(uploadUrl, zipFilepath);
			logger.info(" after uploading completed uploadUrl :: " + uploadUrl + "zipFilepath :: "
					+ zipFilepath.toString());
		} catch (IOException ioe) {
			logger.error(ioe.getMessage());
			hasError = true;
		} catch (Exception e) {
			logger.error(e.getMessage());
			hasError = true;
		}

		if (hasError) {
			logger.info("Returning Error!!!");
			return ResponseEntity.status(HttpStatus.BAD_REQUEST) // Set the HTTP status code (e.g., 400 Bad Request)
					.body("File Transfer Failed!!!"); // Provide an error message in the body
		}

		logger.info("Returning Succussfully!!!");

		return ResponseEntity.ok(response);
	}

	@PostMapping("/saveDayPartsData")
	public ResponseEntity<String> saveDayPartsData(
	        @RequestParam("updatedDayParts") String updatedDayParts,
	        @RequestParam("stationame") String stationame) {

	    try {
	        Path configPath = Paths.get(downloadpath, stationame, "TcpTTProductExportPC", "Config");
	        Files.createDirectories(configPath);

	        Path filePath = configPath.resolve("DayPartsConfigInfo.txt");

	        // Clear and write new content
	        Files.writeString(filePath, updatedDayParts, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

	        logger.info("DayPartsConfigInfo.txt updated at " + filePath);
	        return ResponseEntity.ok("DayPartsConfigInfo.txt saved successfully!");
	    } catch (IOException e) {
	        logger.error(" Failed to save DayPartsConfigInfo.txt: " + e.getMessage());
	        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
	                .body("Error saving DayPartsConfigInfo.txt: " + e.getMessage());
	    }
	}

	
	
	@PostMapping("/api/SaveEndpoint")
	public ResponseEntity<String> handleSaveRequest(@RequestBody(required = false) String requestBody) {
		// Process the requestBody if needed
		String response = ("Data received successfully!!!" + requestBody);
		// response.put("message", "Data received successfully!!!"+requestBody);
		return ResponseEntity.ok(response);
	}

	public void zipFolder(String sourceFolderPath, String zipFileName) throws IOException {
		File sourceFolder = new File(sourceFolderPath);
		if (!sourceFolder.exists()) {
			throw new FileNotFoundException("Source folder does not exist: " + sourceFolderPath);
		}

		try (FileOutputStream fos = new FileOutputStream(zipFileName); ZipOutputStream zos = new ZipOutputStream(fos)) {
			zipFile(sourceFolder, sourceFolder.getName(), zos);
		}
	}

	private void zipFile(File fileToZip, String fileName, ZipOutputStream zos) throws IOException {
		if (fileToZip.isHidden()) {
			return;
		}
		if (fileToZip.isDirectory()) {
			if (!fileName.endsWith("/")) {
				fileName += "/";
			}
			zos.putNextEntry(new ZipEntry(fileName));
			zos.closeEntry();
			File[] children = fileToZip.listFiles();
			if (children != null) {
				for (File childFile : children) {
					zipFile(childFile, fileName + childFile.getName(), zos);
				}
			}
			return;
		}
		try (FileInputStream fis = new FileInputStream(fileToZip)) {
			ZipEntry zipEntry = new ZipEntry(fileName);
			zos.putNextEntry(zipEntry);
			byte[] buffer = new byte[1024];
			int len;
			while ((len = fis.read(buffer)) >= 0) {
				zos.write(buffer, 0, len);
			}
		}
	}

	private void uploadFile(String uploadUrl, Path filePath) throws IOException {
		File file = filePath.toFile();

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);

		HttpEntity<FileSystemResource> requestEntity = new HttpEntity<>(new FileSystemResource(file), headers);
		RestTemplate restTemplate = new RestTemplate();
		ResponseEntity<String> response = restTemplate.exchange(uploadUrl, HttpMethod.POST, requestEntity,
				String.class);

		System.out.println("Upload response: " + response.getBody());
	}
}
