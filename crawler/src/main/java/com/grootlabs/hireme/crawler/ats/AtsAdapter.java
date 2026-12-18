package com.grootlabs.hireme.crawler.ats;

import com.grootlabs.hireme.crawler.company.AtsType;

/** Reads the job boards of one hiring system. To support a new system, add one class that implements this. */
public interface AtsAdapter {

    AtsType type();

    /** Never throws: any problem comes back as a failed result. */
    FetchResult fetch(Board board);
}
