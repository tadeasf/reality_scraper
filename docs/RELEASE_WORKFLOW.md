# 🚀 Release Workflow Documentation

This document explains how the automated release and build workflow works for the Reality Scraper project.

## 📋 Overview

The release workflow automatically:
- 🔢 Bumps version numbers based on commit messages or manual input
- 🏗️ Builds the JAR file using Maven
- 📝 Generates changelog from commit history
- 🏷️ Creates Git tags
- 📦 Publishes GitHub releases with JAR attachments

## 🔄 Trigger Methods

### 1. Manual Trigger (Recommended)
Go to **Actions** → **🚀 Release & Build** → **Run workflow**

Options:
- **Version bump type**: `patch`, `minor`, or `major`
- **Custom release notes**: Optional additional notes for the release

### 2. Automatic on PR Merge
When you merge a pull request to the `main` branch, the workflow automatically determines the version bump based on commit messages:

- **Major bump** (`1.0.0` → `2.0.0`): Commits starting with `BREAKING` or `breaking`
- **Minor bump** (`1.0.0` → `1.1.0`): Commits starting with `feat` or `feature`
- **Patch bump** (`1.0.0` → `1.0.1`): All other commits

### 3. Manual Release Creation
When you manually create a release on GitHub, the workflow will build and attach the JAR file.

## 📝 Commit Message Conventions

To get automatic version bumping, use these prefixes:

```bash
# Major version bump (breaking changes)
git commit -m "BREAKING: Remove deprecated API endpoints"
git commit -m "breaking: Change database schema"

# Minor version bump (new features)
git commit -m "feat: Add new apartment filtering options"
git commit -m "feature: Implement email notifications"

# Patch version bump (bug fixes, improvements)
git commit -m "fix: Resolve scraping timeout issues"
git commit -m "improve: Better error handling"
git commit -m "docs: Update API documentation"
```

## 🏗️ What Gets Built

The workflow creates:
- 📦 **JAR file**: `reality-scraper-vX.X.X.jar` (ready to run)
- 📋 **Changelog**: Automatically generated from commits
- 🏷️ **Git tag**: `vX.X.X`
- 🚀 **GitHub Release**: With JAR attached

## 📁 Release Assets

Each release includes:
- **Main JAR file**: Can be run with `java -jar reality-scraper-vX.X.X.jar`
- **Source code** (automatically added by GitHub)
- **Generated changelog** with categorized changes

## 🔧 Running a Release JAR

Once downloaded from the release:

```bash
# Make sure you have Java 21+
java -version

# Run the application
java -jar reality-scraper-v1.0.0.jar

# With custom configuration
java -jar reality-scraper-v1.0.0.jar --spring.profiles.active=prod
```

## 🔒 Required Permissions

The workflow requires:
- ✅ **Contents: Write** - To create releases and push tags
- ✅ **Pull Requests: Read** - To read PR information
- ✅ **Actions: Read** - To access workflow information

## 🚨 Troubleshooting

### Workflow Fails to Push Tags
- Ensure the repository settings allow Actions to create and approve pull requests
- Check that `GITHUB_TOKEN` has sufficient permissions

### JAR File Not Found
- Verify that Maven build completed successfully
- Check that the `target/` directory contains the expected JAR file

### Version Not Updating
- Make sure the `pom.xml` version format is standard (`X.X.X` or `X.X.X-SNAPSHOT`)
- Check that Maven versions plugin is working correctly

## 🎯 Best Practices

1. **Use descriptive commit messages** for better changelog generation
2. **Test major changes** before merging to main
3. **Use manual triggers** for important releases to have full control
4. **Review generated changelogs** before publishing releases
5. **Keep release notes** informative for users

## 📊 Example Workflow Run

```
🔍 Current version: 1.2.3-SNAPSHOT
📈 Next version: 1.2.4 (patch bump)
🔨 Building JAR file...
📋 Generating changelog...
🏷️ Creating tag v1.2.4...
🚀 Publishing release...
✅ Release v1.2.4 published successfully!
```

## 🔗 Related Files

- `.github/workflows/release.yml` - Main workflow file
- `pom.xml` - Maven configuration with version
- `CHANGELOG.md` - Generated during release process

---

**Need help?** Check the [Actions tab](../../actions) for workflow run details and logs. 