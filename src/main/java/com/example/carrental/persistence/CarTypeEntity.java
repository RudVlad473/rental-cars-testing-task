package com.example.carrental.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "car_type")
public class CarTypeEntity {

	@Id
	private String code;

	private int fleetSize;

	protected CarTypeEntity() {
	}

	public CarTypeEntity(String code, int fleetSize) {
		this.code = code;
		this.fleetSize = fleetSize;
	}

	public String getCode() {
		return code;
	}

	public int getFleetSize() {
		return fleetSize;
	}
}
