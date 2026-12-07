# Scenarios

## Fetch-Airport-Info
User is able to use city name to fetch all the airports in the city.
Optionally provides state and Country which further narrow down the search. 
Add secondary index on Airport table (city, state, country)

[Spec location](./specs/001-Fetch-Airport-Info.md)
e.g. 
- Bengaluru is city name
  - return
    - ICAO Name: VOBL
    - Airport friendly Name: Kempegowda International Airport
    - Location (City, State, Country): Bengaluru,Karnataka,India
- Bengaluru, Karnataka
  - same result as above
- Bengaluru karnataka india
  - same result
- Bangalore
  - Though its another name of Bengaluru, since it's not present in our db, return empty airport list
- Ben (prefix), null, empty
  - No city with this name, return empty airport list.

Out of scope.
- City, state or country spelling correction
- search airport using prefix of city, state or country.

DB
- Airport Table
  - add column
    - isOperational = boolean. Default True

APIs
- AirportController (/airports)
  - It provides APIs which are for public and admin use
  - GET city, optional (state and country)
    - Return [{ICAO, Airport Name, City, State, Country}].
  
- AirportAdminController (/admin/airports)
  - Provide APIs for admin use only which will be behind the security gate later.
  - POST support of bulk query to add ICAO, city, state, country, airport name
    - Normalize the city, state, country and Airport Name
      - First letter is capital. rest remain as it is.
      - Multiple spaces between words is replaced with single space.
  - If entry already present, return 409. Comparison is based upon the ICAO which is compared using lower()
  - Limit of batch = 100. Make it configurable. set default to 100 in application.yaml file
  - PUT set isOperational = True
    - Input: ICAO
  - PUT update city, state, country, Airport name
    - Doesn't update isOperational = True
    - Only update the other information.
    - Apply same normalization here as mentioned in POST call.
  - DELETE soft delete. set isOperation = False
    - Input: ICAO
    - Return 200. 

Service
- AirportInfoService
- match the city, state and country in lower case
- exclude those whose isOperational = False
- in case of more than one airport
  - sort asc by Country
  - sort asc by State
  - sort asc by city
  - sort asc by airport name

Repository
- name: AirportInfoRepository
- use @Query to form query

Test cases
1. Provide valid city, more than one Airport is returned.
2. Provide valid city, single airport is returned because only one airport is available.
3. Provide valid city, state, airports are returned.
4. Provide valid city, state, country, airports are retuned.
5. provide invalid city, state and country or combination of any, empty airport is retuned.
6. Delete city,state, country of given ICAO mark isOperational = False
7. Provide valid city, ICAO with isOperational = False isn't returned