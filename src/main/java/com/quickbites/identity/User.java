package com.quickbites.identity;
import com.quickbites.shared.BaseEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(name="_user")
public class User extends BaseEntity {
    private boolean verified = true;
    private boolean suspended;
    public boolean canLogin() { return verified && !suspended; }
    public void setVerified(boolean verified) { this.verified = verified; }
    void setSuspended(boolean suspended) { this.suspended = suspended; }

	public User() {}

	@Id
	@GeneratedValue(strategy=GenerationType.IDENTITY)
	@Column(updatable=false)
	private int id;

	@Column(nullable=false)
	private String firstName;

	@Column(nullable=false)
	private String lastName;

	@Column(unique=true,nullable=false)
	private String userName;

	private String password;

	@Column(unique=true)
	@NotNull
	@NotBlank
	private String email;

	@Column(unique=true, nullable=true)
	private String phone;


	@ManyToMany(fetch = FetchType.LAZY)
	@org.hibernate.annotations.BatchSize(size=50)
	@JoinTable(
			name="user_roles",
			joinColumns = @JoinColumn(name="user_id"),
			inverseJoinColumns = @JoinColumn(name="role_id")
			)
	private Set<UserRole> roles = new HashSet<>();


	@OneToMany(mappedBy ="user",cascade=CascadeType.ALL,orphanRemoval=true)
	private List<Address> address = new ArrayList<>();


	public int getId() {
		return id;
	}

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

	public String getPhone() {
		return phone;
	}

	public void setPhone(String phone) {
		this.phone = phone;
	}

	public Set<UserRole> getRoles(){
		return this.roles;
	}

	public void setRoles(Set<UserRole> role) {
		this.roles = role;
	}

	public List<Address> getAddress() {
		return address;
	}

	public void setAddress(List<Address> address) {
		this.address = address;
	}



}
