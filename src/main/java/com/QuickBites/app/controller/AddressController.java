package com.QuickBites.app.controller;

import com.QuickBites.app.utilities.Pages;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.RequestParam;

import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.QuickBites.app.DTO.AddressRequestDTO;
import com.QuickBites.app.DTO.AddressResponseDTO;
import com.QuickBites.app.services.AddressService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/user/addresses")
@Tag(name="Address Access", description = "Access address of User")
public class AddressController {

    private final AddressService addressService;
    public AddressController(AddressService addressService) { this.addressService = addressService; }

    @GetMapping("/{addressId}")
    public AddressResponseDTO get(@PathVariable Long addressId, Authentication auth) {
        return addressService.get(addressId, auth.getName());
    }

    @PutMapping("/{addressId}")
    public AddressResponseDTO update(@PathVariable Long addressId, @Valid @RequestBody AddressRequestDTO body, Authentication auth) {
        return addressService.update(addressId, body, auth.getName());
    }

    @PostMapping
    public ResponseEntity<AddressResponseDTO> saveAddress(@Valid @RequestBody AddressRequestDTO dto,
                                                          Authentication authentication) {
        String username = authentication.getName();
        AddressResponseDTO savedAddress = addressService.saveAddress(dto, username);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedAddress);
    }

    @GetMapping
    public PagedModel<AddressResponseDTO> getUserAddresses(Authentication authentication,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(addressService.getAddressesForUser(authentication.getName(), Pages.byId(page, size)));
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> deleteAddress(@PathVariable(name="addressId") Long addressId,
                                              Authentication authentication) {
        String username = authentication.getName();
        addressService.deleteAddress(addressId, username);
        return ResponseEntity.noContent().build();
    }
}
