package vn.gr2.demo.controller;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/images")
public class ImageController {

    @Value("${python.api.url}")
    private String pythonApiUrl;

    private final RestTemplate restTemplate;
    public ImageController(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }
    
    @GetMapping("/upload")
    public String uploadImage(){
        return "uploadFile";
    }

    @GetMapping("/test")
    public String index(Model model) {
        // check api
        try {
            ResponseEntity<Map> healthCheck = restTemplate.getForEntity(
                pythonApiUrl + "/health", 
                Map.class
            );
            model.addAttribute("apiStatus", "online");
            model.addAttribute("apiUrl", pythonApiUrl);
        } catch (Exception e) {
            model.addAttribute("apiStatus", "offline");
            model.addAttribute("apiError", e.getMessage());
        }
        return "index";
    }

    @PostMapping("/detect")
    public String detectViolation(
            @RequestParam("image") MultipartFile image,
            Model model,
            RedirectAttributes redirectAttributes) {
        
        // Validate input
        if (image.isEmpty()) {
            redirectAttributes.addFlashAttribute("message", "Vui lòng chọn một ảnh!");
            redirectAttributes.addFlashAttribute("messageType", "error");
            return "redirect:/";
        }

        // Kiểm tra định dạng file
        String contentType = image.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            redirectAttributes.addFlashAttribute("message", "File không đúng định dạng ảnh!");
            redirectAttributes.addFlashAttribute("messageType", "error");
            return "redirect:/";
        }

        // Kiểm tra kích thước file (max 10MB)
        if (image.getSize() > 10 * 1024 * 1024) {
            redirectAttributes.addFlashAttribute("message", "Kích thước file vượt quá 10MB!");
            redirectAttributes.addFlashAttribute("messageType", "error");
            return "redirect:/";
        }

        try {
            // Chuẩn bị request gửi đến Python API
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            
            // Thêm header để bypass ngrok warning page
            headers.add("ngrok-skip-browser-warning", "true");

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("image", new ByteArrayResource(image.getBytes()) {
                @Override
                public String getFilename() {
                    return image.getOriginalFilename();
                }
            });

            HttpEntity<MultiValueMap<String, Object>> requestEntity = 
                new HttpEntity<>(body, headers);

            System.out.println(" Sending request to: " + pythonApiUrl + "/detect");
            System.out.println(" File: " + image.getOriginalFilename() + 
                             " (" + image.getSize() + " bytes)");

            // Gọi Python API
            ResponseEntity<Map> response = restTemplate.postForEntity(
                pythonApiUrl + "/detect",
                requestEntity,
                Map.class
            );

            System.out.println("Response status: " + response.getStatusCode());

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> result = response.getBody();
                
                Boolean success = (Boolean) result.get("success");
                
                if (success != null && success) {
                    // Lấy kết quả
                    List<Map<String, Object>> detections = 
                        (List<Map<String, Object>>) result.get("detections");
                    String resultImage = (String) result.get("result_image");
                    Integer totalDetections = (Integer) result.get("total_detections");
                    
                    // Đếm số vi phạm (không tính no_violation)
                    long violationCount = detections.stream()
                        .filter(d -> !"no_violation".equals(d.get("violation")))
                        .count();
                    
                    model.addAttribute("success", true);
                    model.addAttribute("detections", detections);
                    model.addAttribute("resultImage", resultImage);
                    model.addAttribute("totalDetections", totalDetections);
                    model.addAttribute("violationCount", violationCount);
                    model.addAttribute("originalFileName", image.getOriginalFilename());
                    model.addAttribute("message", "Phát hiện hoàn tất!");
                    model.addAttribute("messageType", "success");
                    
                    System.out.println("Detection completed: " + totalDetections + 
                                     " objects, " + violationCount + " violations");
                    
                    return "result";
                } else {
                    String error = (String) result.get("error");
                    redirectAttributes.addFlashAttribute("message", 
                        "Lỗi xử lý: " + (error != null ? error : "Unknown error"));
                    redirectAttributes.addFlashAttribute("messageType", "error");
                    return "redirect:/";
                }
            } else {
                redirectAttributes.addFlashAttribute("message", 
                    "API trả về lỗi: " + response.getStatusCode());
                redirectAttributes.addFlashAttribute("messageType", "error");
                return "redirect:/";
            }

        } catch (RestClientException e) {
            System.err.println(" API Connection Error: " + e.getMessage());
            redirectAttributes.addFlashAttribute("message", 
                "Không thể kết nối với API Python. Vui lòng kiểm tra xem Colab có đang chạy không!");
            redirectAttributes.addFlashAttribute("messageType", "error");
            return "redirect:/";
            
        } catch (IOException e) {
            System.err.println("File Error: " + e.getMessage());
            redirectAttributes.addFlashAttribute("message", 
                "Lỗi đọc file: " + e.getMessage());
            redirectAttributes.addFlashAttribute("messageType", "error");
            return "redirect:/";
            
        } catch (Exception e) {
            System.err.println("Unexpected Error: " + e.getMessage());
            e.printStackTrace();
            redirectAttributes.addFlashAttribute("message", 
                "Lỗi không xác định: " + e.getMessage());
            redirectAttributes.addFlashAttribute("messageType", "error");
            return "redirect:/";
        }
    }

    @GetMapping("/test-api")
    @ResponseBody
    public ResponseEntity<?> testApi() {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.add("ngrok-skip-browser-warning", "true");
            
            HttpEntity<String> entity = new HttpEntity<>(headers);
            
            ResponseEntity<Map> response = restTemplate.exchange(
                pythonApiUrl + "/health",
                HttpMethod.GET,
                entity,
                Map.class
            );
            
            return ResponseEntity.ok(Map.of(
                "status", "success",
                "message", "API đang hoạt động",
                "apiUrl", pythonApiUrl,
                "response", response.getBody()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                    "status", "error",
                    "message", "Không thể kết nối đến API",
                    "apiUrl", pythonApiUrl,
                    "error", e.getMessage()
                ));
        }
    }

    

}