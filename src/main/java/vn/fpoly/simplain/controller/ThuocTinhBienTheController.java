package vn.fpoly.simplain.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.service.ThuocTinhBienTheService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/thuoc-tinh-bien-the/api")
public class ThuocTinhBienTheController {

    private final ThuocTinhBienTheService service;

    public ThuocTinhBienTheController(ThuocTinhBienTheService service) {
        this.service = service;
    }

    @GetMapping
    public List<ThuocTinhBienThe> layDanhSach() {
        return service.layTatCa();
    }

    @PostMapping
    public ResponseEntity<?> them(@Valid @RequestBody ThuocTinhBienThe definition) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.them(definition));
        } catch (IllegalArgumentException e) {
            return loi(e);
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> sua(@PathVariable Long id, @Valid @RequestBody ThuocTinhBienThe definition) {
        try {
            return ResponseEntity.ok(service.sua(id, definition));
        } catch (IllegalArgumentException e) {
            return loi(e);
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> ngungSuDung(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(service.ngungSuDung(id));
        } catch (IllegalArgumentException e) {
            return loi(e);
        }
    }

    private ResponseEntity<Map<String, String>> loi(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
    }
}
