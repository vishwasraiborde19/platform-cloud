package com.platform.configserver.controllers.mvc;

import com.platform.configserver.entities.Property;
import com.platform.configserver.services.config.PropertyService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RequestMapping(value = "/properties")
public class ConfigDataController {

    private final PropertyService propertyService;

    ConfigDataController(PropertyService propertyService) {
        this.propertyService = propertyService;
    }


     @GetMapping("/ui")
    public String modernUI(Model model) {
        model.addAttribute("propertyList", propertyService.getAll());
        return "property_modern";
    }

    @GetMapping("/update/{id}")
    public String editProperty(@PathVariable("id") Long id, Model model) {
        return "redirect:/properties/ui?edit=" + id;
    }

    @PostMapping("/save")
    public String save(@ModelAttribute("property") Property property,
                       Model model) {
        propertyService.addProperty(property);
        // Always return to modern UI since other UI components are removed
        return "redirect:/properties/ui";
    }

    @GetMapping("/delete/{id}")
    public String deleteProperty(@PathVariable(value = "id") long id) {
        propertyService.delete(id);
        return "redirect:/properties/ui";
    }


   @GetMapping(value = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<List<Property>> apiList() {
        List<Property> list = propertyService.getAll();
        return ResponseEntity.ok(list);
    }

    @GetMapping(value = "/api/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Property> apiGet(@PathVariable("id") Long id) {
        Property p = propertyService.getById(id);
        if (p == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok(p);
    }

    @PostMapping(value = "/api", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Property> apiSave(@RequestBody Property property) {
        Property saved = propertyService.addProperty(property);
        HttpStatus status = (saved.getId() == null) ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(saved);
    }

    @DeleteMapping(value = "/api/{id}")
    @ResponseBody
    public ResponseEntity<Void> apiDelete(@PathVariable("id") Long id) {
        propertyService.delete(id);
        return ResponseEntity.noContent().build();
    }

}
