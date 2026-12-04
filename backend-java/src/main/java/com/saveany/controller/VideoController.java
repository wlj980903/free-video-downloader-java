package com.saveany.controller;

import com.saveany.dto.ApiRequests;
import com.saveany.service.DouyinParserService;
import com.saveany.service.YtDlpService;
import com.saveany.util.JsonMaps;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import javax.validation.Valid;
import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api")
public class VideoController {

    private final YtDlpService ytDlpService;
    private final DouyinParserService douyinParserService;
    private final OkHttpClient httpClient;

    public VideoController(YtDlpService ytDlpService, DouyinParserService douyinParserService) {
        this.ytDlpService = ytDlpService;
        this.douyinParserService = douyinParserService;
        this.httpClient = new OkHttpClient.Builder()
                .followRedirects(true)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    @PostMapping("/parse")
    public Map<String, Object> parse(@Valid @RequestBody ApiRequests.UrlRequest req) {
        try {
            Map<String, Object> data;
            if (DouyinParserService.isDouyinUrl(req.getUrl())) {
                data = douyinParserService.parse(req.getUrl());
            } else {
                data = ytDlpService.parseVideo(req.getUrl());
            }
            return JsonMaps.success(data);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "解析失败: " + e.getMessage());
        }
    }

    @PostMapping("/download")
    public ResponseEntity<FileSystemResource> download(@Valid @RequestBody ApiRequests.DownloadRequest req) {
        try {
            Map<String, Object> result;
            if (DouyinParserService.isDouyinUrl(req.getUrl())) {
                result = douyinParserService.download(req.getUrl());
            } else {
                result = ytDlpService.downloadVideo(req.getUrl(), req.getFormat_id());
            }
            File file = new File(String.valueOf(result.get("filepath")));
            if (!file.isFile()) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "下载的文件不存在");
            }
            String filename = String.valueOf(result.get("filename"));
            String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8.name()).replace("+", "%20");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(file.length())
                    .body(new FileSystemResource(file));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "下载失败: " + e.getMessage());
        }
    }

    @PostMapping("/direct-url")
    public Map<String, Object> directUrl(@Valid @RequestBody ApiRequests.DownloadRequest req) {
        try {
            return JsonMaps.success(ytDlpService.getDirectUrl(req.getUrl(), req.getFormat_id()));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "获取直链失败: " + e.getMessage());
        }
    }

    @GetMapping("/proxy/thumbnail")
    public ResponseEntity<StreamingResponseBody> proxyThumbnail(@RequestParam("url") String url) {
        try {
            Request request = new Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Referer", url)
                    .get()
                    .build();
            Response response = httpClient.newCall(request).execute();
            if (!response.isSuccessful() || response.body() == null) {
                response.close();
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "缩略图加载失败");
            }
            ResponseBody body = response.body();
            String contentType = response.header("Content-Type", "image/jpeg");
            byte[] bytes = body.bytes();
            response.close();
            StreamingResponseBody stream = out -> out.write(bytes);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
                    .body(stream);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "缩略图加载失败");
        }
    }
}
