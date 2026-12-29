package com.QuickBites.app.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.QuickBites.app.entities.Address;

public interface AddressRepository extends JpaRepository<Address,Long>{
	Page<Address> findByUserUserName(String username, Pageable page);
	Optional<Address> findByIdAndUserUserName(Long addressId, String userName);
	
}
