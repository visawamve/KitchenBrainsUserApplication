package com.mve.dto;

public class IPAddress {
	private String username;
	private String password;
	public IPAddress() {
		super();
	}
	public IPAddress(String username,String password) {
		super();
		this.username = username;
		this.password = password;
	}
	
	public String getUsername() {
		return username;
	}
	public void setUsername(String username) {
		this.username = username;
	}
	public String getPassword() {
		return password;
	}
	public void setPassword(String password) {
		this.password = password;
	}
	@Override
	public String toString() {
		return "IpAddrress [username=" + username + ", password=" + password + "]";
	}
	

}