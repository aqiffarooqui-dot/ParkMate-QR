export type Vehicle = {
  id: string
  registration: string
  type: 'Car' | 'Bike' | 'Scooter' | 'Other'
  makeModel: string
  color: string
  displayName: string
  notes: string
  createdAt?: number
  updatedAt?: number
}

export type VehicleInput = Omit<Vehicle, 'id' | 'createdAt' | 'updatedAt'>