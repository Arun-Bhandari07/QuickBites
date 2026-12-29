package com.QuickBites.app.DTO;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

	public class CustomerRegisterRequest {
		
		public CustomerRegisterRequest() {}
		
		@NotBlank(message="Firstname should be filled")
		@Size(max=80)
		private String firstName;
		
		@NotBlank(message="Lastname should be filled")
		@Size(max=80)
		private String lastName;
		
		@NotBlank(message="Username must not be blank")
		@Pattern(regexp="[A-Za-z0-9_.-]{3,30}", message="Use 3-30 letters, digits, dots, underscores or hyphens")
		private String userName;
		
		@NotBlank(message="Password must not be empty")
		@Size(min=8, max=72)
		private String password;
		
		@NotBlank
		@Size(max=254)
		@Email(message = "Invalid email format")
		private String email;
		
	
	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

	public String getUserName() {
		return userName;
	}

	public void setUserName(String userName) {
		this.userName = userName;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}



	
	
	
}
