package com.quickbites.catalog;


public record CategoryResponseDTO(Long id, String name, String description, String imageUrl, boolean active) {}
