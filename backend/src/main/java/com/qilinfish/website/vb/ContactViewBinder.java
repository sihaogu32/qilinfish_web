package com.qilinfish.website.vb;

/**
 * ViewBinder for the contact page — owns email and working hours.
 */
public class ContactViewBinder {

    private String pageTitle;
    private String email;
    private String workingHours;

    public ContactViewBinder() { }

    public String getPageTitle() { return pageTitle; }
    public void setPageTitle(String __pageTitle) { this.pageTitle = __pageTitle; }

    public String getEmail() { return email; }
    public void setEmail(String __email) { this.email = __email; }

    public String getWorkingHours() { return workingHours; }
    public void setWorkingHours(String __workingHours) { this.workingHours = __workingHours; }
}
