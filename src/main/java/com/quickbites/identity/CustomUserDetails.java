package com.quickbites.identity;


import java.util.Collection;
import java.util.stream.Stream;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;


public class CustomUserDetails implements UserDetails {
    @Override public boolean isEnabled() { return user.canLogin(); }

	private final User user;

	public CustomUserDetails(User user) {
		this.user = user;
	}

	@Override
	public String getUsername() {
		return user.getUserName();
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities(){
		return user.getRoles()
				.stream()
				.flatMap(role -> Stream.concat(Stream.of(role.getRole()),
						role.getPermissions().stream().map(p -> p.getName())))
				.distinct().map(SimpleGrantedAuthority::new).toList();
	}

	@Override
	public String getPassword() {
		return user.getPassword();
	}

	@Override
	public boolean isAccountNonExpired() {
		return true;
	}

	@Override
	public boolean isAccountNonLocked() {
		return true;
	}

	public User getUser() {
		return user;
	}

}
