package com.QuickBites.app.services;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.QuickBites.app.entities.User;
import com.QuickBites.app.repositories.UserRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService {
	
	private final UserRepository userRepo;
	public CustomUserDetailsService(UserRepository userRepo) { this.userRepo = userRepo; }
	
	@Override
	public CustomUserDetails loadUserByUsername(String userName){
		 User user = userRepo.findByUserName(userName)
				.orElseThrow(()-> new UsernameNotFoundException("Cannot find username:"+userName));        
		return new CustomUserDetails(user);
	}
	
}
