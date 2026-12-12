export type Vehicle = {
  id: string
  registration: string
  type: 'Car' | 'Bike' | 'Scooter' | 'Other'
  makeModel: string
  color: string
  displayName: string
  notes: string
  qrToken?: string
  qrDisabled?: boolean
  contactPhone?: string
  showPhone?: boolean
  shareContact?: boolean
  showCall?: boolean
  showSms?: boolean
  showWhatsApp?: boolean
  createdAt?: number
  updatedAt?: number
}

export type VehicleInput = Omit<Vehicle, 'id' | 'createdAt' | 'updatedAt'>

export type ParkingReport = {
  id: string
  category: string
  message: string
  createdAt: number
}

export type ParkingLocation = {
  id: string
  latitude: number
  longitude: number
  accuracy: number
  createdAt: number
}
