-- Running this script will drop and recreate the dealership_crm database.

DROP DATABASE IF EXISTS dealership_crm;
CREATE DATABASE dealership_crm;
USE dealership_crm;

-- 1. CUSTOMER
CREATE TABLE CUSTOMER (
    CustomerID INT AUTO_INCREMENT PRIMARY KEY,
    FirstName VARCHAR(50) NOT NULL,
    LastName VARCHAR(50) NOT NULL,
    Phone VARCHAR(20),
    Email VARCHAR(100),
    StreetAddress VARCHAR(100),
    City VARCHAR(50),
    State VARCHAR(20),
    PostalCode VARCHAR(15),
    CreatedDate DATE NOT NULL DEFAULT (CURRENT_DATE)
);

-- 2. VEHICLE_TYPE
CREATE TABLE VEHICLE_TYPE (
    VehicleTypeID INT AUTO_INCREMENT PRIMARY KEY,
    Make VARCHAR(50) NOT NULL,
    Model VARCHAR(50) NOT NULL,
    Year INT NOT NULL,
    BodyStyle VARCHAR(30) NOT NULL,
    UNIQUE (Make, Model, Year)
);

-- 3. VEHICLE
CREATE TABLE VEHICLE (
    VIN VARCHAR(17) PRIMARY KEY,
    VehicleTypeID INT NOT NULL,
    Mileage INT NOT NULL CHECK (Mileage >= 0),
    ExteriorColor VARCHAR(30),
    TrimLevel VARCHAR(40),
    AcquisitionCost DECIMAL(10, 2) CHECK (AcquisitionCost IS NULL OR AcquisitionCost >= 0),
    InventoryStatus VARCHAR(20) NOT NULL CHECK (InventoryStatus IN ('In-Stock', 'Sold', 'Customer-Owned')),
    FOREIGN KEY (VehicleTypeID) REFERENCES VEHICLE_TYPE(VehicleTypeID) ON DELETE RESTRICT
);

-- 4. SALESPERSON
CREATE TABLE SALESPERSON (
    EmployeeID INT AUTO_INCREMENT PRIMARY KEY,
    Name VARCHAR(80) NOT NULL,
    Phone VARCHAR(20) NOT NULL
);

-- 5. SALE_TRANSACTION
CREATE TABLE SALE_TRANSACTION (
    SaleID INT AUTO_INCREMENT PRIMARY KEY,
    CustomerID INT NOT NULL,
    VIN VARCHAR(17) NOT NULL UNIQUE,
    EmployeeID INT NOT NULL,
    SaleDate DATE NOT NULL,
    SalePrice DECIMAL(10, 2) NOT NULL CHECK (SalePrice >= 0),
    SalesTax DECIMAL(10, 2) NOT NULL CHECK (SalesTax >= 0),
    ProcessingFee DECIMAL(10, 2) NOT NULL CHECK (ProcessingFee >= 0),
    TotalAmount DECIMAL(10, 2) NOT NULL CHECK (TotalAmount >= 0),
    PaymentMethod VARCHAR(30) NOT NULL,
    FOREIGN KEY (CustomerID) REFERENCES CUSTOMER(CustomerID) ON DELETE RESTRICT,
    FOREIGN KEY (VIN) REFERENCES VEHICLE(VIN) ON DELETE RESTRICT,
    FOREIGN KEY (EmployeeID) REFERENCES SALESPERSON(EmployeeID) ON DELETE RESTRICT
);

-- 6. MAINTENANCE_PACKAGE
CREATE TABLE MAINTENANCE_PACKAGE (
    PackageID INT AUTO_INCREMENT PRIMARY KEY,
    PackageName VARCHAR(60) NOT NULL UNIQUE,
    Description TEXT,
    StandardLaborHours DECIMAL(5, 2) NOT NULL CHECK (StandardLaborHours >= 0),
    BasePackageFee DECIMAL(10, 2) NOT NULL CHECK (BasePackageFee >= 0)
);

-- 7. SERVICE_APPOINTMENT
CREATE TABLE SERVICE_APPOINTMENT (
    AppointmentID INT AUTO_INCREMENT PRIMARY KEY,
    CustomerID INT NOT NULL,
    VIN VARCHAR(17) NOT NULL,
    PackageID INT NULL,
    ScheduledDateTime DATETIME NOT NULL,
    DropOffDateTime DATETIME NULL,
    PickUpDateTime DATETIME NULL,
    EstimatedDurationHours DECIMAL(5, 2),
    ServiceStatus VARCHAR(20) NOT NULL CHECK (ServiceStatus IN ('Booked', 'In-Progress', 'Completed', 'Invoiced', 'Cancelled')),
    CHECK (PickUpDateTime IS NULL OR DropOffDateTime IS NULL OR PickUpDateTime >= DropOffDateTime),
    FOREIGN KEY (CustomerID) REFERENCES CUSTOMER(CustomerID) ON DELETE RESTRICT,
    FOREIGN KEY (VIN) REFERENCES VEHICLE(VIN) ON DELETE RESTRICT,
    FOREIGN KEY (PackageID) REFERENCES MAINTENANCE_PACKAGE(PackageID) ON DELETE SET NULL
);

-- 8. SERVICE_TEST
CREATE TABLE SERVICE_TEST (
    TestID INT AUTO_INCREMENT PRIMARY KEY,
    TestName VARCHAR(80) NOT NULL,
    TestCategory VARCHAR(40) NOT NULL,
    StandardTestFee DECIMAL(10, 2) NOT NULL CHECK (StandardTestFee >= 0),
    DefaultDurationMinutes INT NOT NULL CHECK (DefaultDurationMinutes >= 0)
);

-- 9. PART
CREATE TABLE PART (
    PartNumber VARCHAR(30) PRIMARY KEY,
    PartName VARCHAR(80) NOT NULL,
    UnitCost DECIMAL(10, 2) NOT NULL CHECK (UnitCost >= 0),
    UnitRetailPrice DECIMAL(10, 2) NOT NULL CHECK (UnitRetailPrice >= 0),
    QuantityOnHand INT NOT NULL CHECK (QuantityOnHand >= 0)
);

-- 10. PACKAGE_TEST_ITEM
CREATE TABLE PACKAGE_TEST_ITEM (
    PackageID INT NOT NULL,
    TestID INT NOT NULL,
    PRIMARY KEY (PackageID, TestID),
    FOREIGN KEY (PackageID) REFERENCES MAINTENANCE_PACKAGE(PackageID) ON DELETE CASCADE,
    FOREIGN KEY (TestID) REFERENCES SERVICE_TEST(TestID) ON DELETE CASCADE
);

-- 11. PACKAGE_PART_ITEM
CREATE TABLE PACKAGE_PART_ITEM (
    PackageID INT NOT NULL,
    PartNumber VARCHAR(30) NOT NULL,
    StandardQuantity INT NOT NULL CHECK (StandardQuantity > 0),
    PRIMARY KEY (PackageID, PartNumber),
    FOREIGN KEY (PackageID) REFERENCES MAINTENANCE_PACKAGE(PackageID) ON DELETE CASCADE,
    FOREIGN KEY (PartNumber) REFERENCES PART(PartNumber) ON DELETE CASCADE
);

-- 12. APPOINTMENT_RENDERED_TEST
CREATE TABLE APPOINTMENT_RENDERED_TEST (
    AppointmentID INT NOT NULL,
    TestID INT NOT NULL,
    PerformedDateTime DATETIME NOT NULL,
    TestResultNotes TEXT,
    LaborHoursCharged DECIMAL(5, 2) NOT NULL CHECK (LaborHoursCharged >= 0),
    LaborCostCharged DECIMAL(10, 2) NOT NULL CHECK (LaborCostCharged >= 0),
    PRIMARY KEY (AppointmentID, TestID),
    FOREIGN KEY (AppointmentID) REFERENCES SERVICE_APPOINTMENT(AppointmentID) ON DELETE CASCADE,
    FOREIGN KEY (TestID) REFERENCES SERVICE_TEST(TestID) ON DELETE RESTRICT
);

-- 13. APPOINTMENT_PARTS_CONSUMED
CREATE TABLE APPOINTMENT_PARTS_CONSUMED (
    AppointmentID INT NOT NULL,
    PartNumber VARCHAR(30) NOT NULL,
    QuantityUsed INT NOT NULL CHECK (QuantityUsed > 0),
    BilledUnitPrice DECIMAL(10, 2) NOT NULL CHECK (BilledUnitPrice >= 0),
    TotalPartAmount DECIMAL(10, 2) NOT NULL CHECK (TotalPartAmount >= 0),
    PRIMARY KEY (AppointmentID, PartNumber),
    FOREIGN KEY (AppointmentID) REFERENCES SERVICE_APPOINTMENT(AppointmentID) ON DELETE CASCADE,
    FOREIGN KEY (PartNumber) REFERENCES PART(PartNumber) ON DELETE RESTRICT
);

-- 14. SERVICE_INVOICE
CREATE TABLE SERVICE_INVOICE (
    InvoiceID INT AUTO_INCREMENT PRIMARY KEY,
    AppointmentID INT NOT NULL UNIQUE,
    InvoiceDate DATE NOT NULL,
    TotalLaborCost DECIMAL(10, 2) NOT NULL CHECK (TotalLaborCost >= 0),
    TotalPartsCost DECIMAL(10, 2) NOT NULL CHECK (TotalPartsCost >= 0),
    TaxAmount DECIMAL(10, 2) NOT NULL CHECK (TaxAmount >= 0),
    TotalInvoiceAmount DECIMAL(10, 2) NOT NULL CHECK (TotalInvoiceAmount >= 0),
    PaymentStatus VARCHAR(20) NOT NULL CHECK (PaymentStatus IN ('Unpaid', 'Paid')),
    FOREIGN KEY (AppointmentID) REFERENCES SERVICE_APPOINTMENT(AppointmentID) ON DELETE RESTRICT
);

-- ==================== SEED DATA ====================
INSERT INTO CUSTOMER (FirstName, LastName, Phone, Email, StreetAddress, City, State, PostalCode, CreatedDate) VALUES
('Jordan', 'Mercer', '856-555-0142', 'j.mercer@email.com', '412 Oak Ave', 'Swedesboro', 'NJ', '08085', '2026-09-10'),
('Elena', 'Rostova', '973-555-0198', 'erostova@email.com', '88 Broad St', 'Newark', 'NJ', '07102', '2026-10-02'),
('Marcus', 'Vance', '609-555-0115', 'mvance@email.com', '19 Pine Rd', 'Cherry Hill', 'NJ', '08002', '2026-10-18');

INSERT INTO VEHICLE_TYPE (Make, Model, Year, BodyStyle) VALUES
('Honda', 'Accord', 2026, 'Sedan'),
('Toyota', 'RAV4', 2026, 'SUV'),
('Ford', 'F-150', 2025, 'Truck');

INSERT INTO VEHICLE (VIN, VehicleTypeID, Mileage, ExteriorColor, TrimLevel, AcquisitionCost, InventoryStatus) VALUES
('1HGCV1F30TA000101', 1, 12, 'Platinum White', 'Touring', 28500.00, 'In-Stock'),
('2T3P1RFV8TW000202', 2, 8, 'Blueprint', 'XLE Hybrid', 31200.00, 'In-Stock'),
('1FTFW1E84SFA00303', 3, 15, 'Carbonized Gray', 'Lariat', 44000.00, 'Sold'),
('1HGCV1F19HA000404', 1, 64200, 'Crystal Black', 'EX-L', NULL, 'Customer-Owned');

INSERT INTO SALESPERSON (Name, Phone) VALUES
('Devon Brooks', '973-555-0201'),
('Priya Nair', '973-555-0202');

INSERT INTO SALE_TRANSACTION (CustomerID, VIN, EmployeeID, SaleDate, SalePrice, SalesTax, ProcessingFee, TotalAmount, PaymentMethod) VALUES
(1, '1FTFW1E84SFA00303', 1, '2026-10-25', 49500.00, 3279.38, 499.00, 53278.38, 'Financing');

INSERT INTO MAINTENANCE_PACKAGE (PackageName, Description, StandardLaborHours, BasePackageFee) VALUES
('1-Year Service', 'Synthetic oil change, tire rotation, and 27-point inspection', 1.50, 149.99),
('2-Year Service', 'Full fluid flush, brake inspection, cabin/engine air filters, and diagnostics', 3.00, 329.99);

INSERT INTO SERVICE_TEST (TestName, TestCategory, StandardTestFee, DefaultDurationMinutes) VALUES
('OBD-II Full System Scan', 'Diagnostics', 45.00, 30),
('Brake Pad & Rotor Measurement', 'Safety Inspection', 35.00, 25),
('Battery & Alternator Load Test', 'Electrical', 30.00, 20);

INSERT INTO PART (PartNumber, PartName, UnitCost, UnitRetailPrice, QuantityOnHand) VALUES
('OIL-0W20-SYN', 'Full Synthetic 0W-20 Motor Oil (5Qt)', 22.00, 44.99, 40),
('FLT-OIL-101', 'OEM Spin-On Oil Filter', 6.50, 16.99, 55),
('FLT-AIR-205', 'Engine Air Intake Filter', 12.00, 29.99, 25),
('BRK-PAD-F88', 'Ceramic Front Brake Pad Set', 48.00, 119.99, 14);

INSERT INTO PACKAGE_TEST_ITEM (PackageID, TestID) VALUES
(1, 1),
(1, 3),
(2, 1),
(2, 2),
(2, 3);

INSERT INTO PACKAGE_PART_ITEM (PackageID, PartNumber, StandardQuantity) VALUES
(1, 'OIL-0W20-SYN', 1),
(1, 'FLT-OIL-101', 1),
(2, 'OIL-0W20-SYN', 1),
(2, 'FLT-OIL-101', 1),
(2, 'FLT-AIR-205', 1);

INSERT INTO SERVICE_APPOINTMENT (CustomerID, VIN, PackageID, ScheduledDateTime, DropOffDateTime, PickUpDateTime, EstimatedDurationHours, ServiceStatus) VALUES
(2, '1HGCV1F19HA000404', 2, '2026-12-09 09:00:00', '2026-12-09 09:05:00', NULL, 3.00, 'In-Progress');

INSERT INTO APPOINTMENT_RENDERED_TEST (AppointmentID, TestID, PerformedDateTime, TestResultNotes, LaborHoursCharged, LaborCostCharged) VALUES
(1, 1, '2026-12-09 09:30:00', 'No fault codes detected.', 0.50, 45.00),
(1, 2, '2026-12-09 10:00:00', 'Front brake pads worn to 2mm; replacement recommended.', 0.50, 35.00);

INSERT INTO APPOINTMENT_PARTS_CONSUMED (AppointmentID, PartNumber, QuantityUsed, BilledUnitPrice, TotalPartAmount) VALUES
(1, 'OIL-0W20-SYN', 1, 44.99, 44.99),
(1, 'FLT-OIL-101', 1, 16.99, 16.99),
(1, 'FLT-AIR-205', 1, 29.99, 29.99);
