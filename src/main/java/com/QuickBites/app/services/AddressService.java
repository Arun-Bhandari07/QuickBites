package com.QuickBites.app.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import com.QuickBites.app.DTO.AddressRequestDTO;
import com.QuickBites.app.DTO.AddressResponseDTO;
import com.QuickBites.app.Exception.ResourceNotFoundException;
import com.QuickBites.app.entities.Address;
import com.QuickBites.app.entities.User;
import com.QuickBites.app.repositories.AddressRepository;
import com.QuickBites.app.repositories.UserRepository;

@Service
@Transactional
public class AddressService {

    private final AddressRepository addressRepo;
    private final UserRepository userRepo;

    public AddressService(AddressRepository addressRepo, UserRepository userRepo) {
        this.addressRepo = addressRepo;
        this.userRepo = userRepo;
    }

    private Address owned(Long id, String username) {
        return addressRepo.findByIdAndUserUserName(id, username)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found."));
    }

    public AddressResponseDTO get(Long id, String username) {
        return view(owned(id, username));
    }

    public AddressResponseDTO update(Long id, AddressRequestDTO dto, String username) {
        return apply(owned(id, username), dto);
    }

    
    
    public AddressResponseDTO saveAddress(AddressRequestDTO dto, String username) {
        User user = userRepo.findByUserName(username)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Address address = new Address();
        address.setUser(user);
        return apply(address, dto);
    }

    private AddressResponseDTO apply(Address address, AddressRequestDTO dto) {
        address.setTitle(dto.getTitle());
        address.setFullAddress(dto.getFullAddress());
        address.setLatitude(dto.getLatitude());
        address.setLongitude(dto.getLongitude());

        return view(addressRepo.save(address));
    }

    private AddressResponseDTO view(Address saved) {
        return new AddressResponseDTO(saved.getId(), saved.getTitle(), saved.getFullAddress(), saved.getLatitude(), saved.getLongitude());
    }

    
    
    @Transactional(readOnly=true)
    public Page<AddressResponseDTO> getAddressesForUser(String username, Pageable page) {
        return addressRepo.findByUserUserName(username, page).map(this::view);
    }

    
    
    public void deleteAddress(Long addressId, String username) {
        addressRepo.delete(owned(addressId, username));
    }
}
