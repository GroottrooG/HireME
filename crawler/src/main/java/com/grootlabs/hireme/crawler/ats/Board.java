package com.grootlabs.hireme.crawler.ats;

import com.grootlabs.hireme.crawler.company.AtsType;

/**
 * One company's job board.
 *
 * @param slug the company's name in its hiring system
 */
public record Board(String companyId, AtsType atsType, String slug) {}
