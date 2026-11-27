package service;

import dataaccess.DataAccess;

public class InGameLogicService {
    DataAccess database;

    public InGameLogicService(DataAccess databaseReference) {
        this.database = databaseReference;
    }
}
