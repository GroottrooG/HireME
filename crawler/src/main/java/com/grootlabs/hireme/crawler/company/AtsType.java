package com.grootlabs.hireme.crawler.company;

/** The applicant tracking system (ATS) behind a company's job board. */
public enum AtsType {
    GREENHOUSE,
    LEVER,
    ASHBY,
    WORKDAY,
    SMARTRECRUITERS,
    EIGHTFOLD,
    ICIMS,
    ORACLE,
    TURBOHIRE,
    DARWINBOX,
    KEKA,
    KULA,
    MYNEXTHIRE,
    ZOHO_RECRUIT,
    RECRUITERBOX,
    RADANCY,
    RECRUITEE,

    /** The company built its own job board. */
    IN_HOUSE,

    /** We could not tell from public pages. */
    UNKNOWN
}
